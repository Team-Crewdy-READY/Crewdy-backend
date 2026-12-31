#!/usr/bin/env bash
# GitHub Actions에서 실행: 서버를 찾아 run-container.sh를 SSM으로 보내고 끝날 때까지 기다린다.
# 쓰는 값: DEPLOY_ENV(demo|production), COMMIT, SERVICE_NAME, REGISTRY, AWS_REGION, URGENT(true|false)
set -euo pipefail
cd "$(dirname "$0")"

fail() { echo "::error::$1"; exit 1; }

case "$DEPLOY_ENV" in
  demo) profile=demo ;;
  production) profile=prod ;;
  *) fail "환경은 demo나 production이어야 합니다." ;;
esac
[[ $COMMIT =~ ^[0-9a-f]{40}$ ]] || fail "커밋은 40자리여야 합니다."
[[ $SERVICE_NAME =~ ^[a-z0-9-]+$ ]] || fail "SERVICE_NAME이 비었거나 형식이 다릅니다. GitHub 환경의 Secrets를 확인하세요."

# 하루가 바뀌는 때에는 운영을 배포하지 않는다 (아키텍처 9-2). 급하게 되돌릴 때만 URGENT로 넘긴다
now=$((10#$(TZ=Asia/Seoul date +%H%M)))   # 0010을 8진수로 읽지 않게
if [[ $DEPLOY_ENV == production && ${URGENT:-false} != true ]] && ((now >= 2345 || now <= 10)); then
  fail "23:45~00:10에는 운영을 배포하지 않습니다. 급하면 urgent를 켜고 다시 실행하세요."
fi

repository="$SERVICE_NAME-backend"
aws ecr describe-images --repository-name "$repository" --image-ids "imageTag=$COMMIT" >/dev/null ||
  fail "이 커밋의 이미지가 없습니다. image 워크플로가 끝났는지 확인하세요."

# 여러 팀이 한 계정을 쓰므로 이름이 정확히 같은 서버가 1대일 때만 배포한다
instance_id=$(aws ec2 describe-instances \
  --filters "Name=tag:Name,Values=$SERVICE_NAME-$DEPLOY_ENV-backend" "Name=instance-state-name,Values=running" \
  --query "Reservations[].Instances[].InstanceId" --output text)
count=$(wc -w <<<"$instance_id")
((count == 1)) || fail "켜져 있는 $DEPLOY_ENV 서버가 $((count))대입니다. 1대여야 합니다. 시연 서버라면 켰는지 확인하세요."
echo "::add-mask::$instance_id"

script=$(
  printf '%s=%q\n' \
    IMAGE "$REGISTRY/$repository:$COMMIT" \
    SECRET_NAME "$SERVICE_NAME/$DEPLOY_ENV/backend" \
    SPRING_PROFILE "$profile" \
    AWS_REGION "$AWS_REGION"
  cat run-container.sh
)
encoded=$(base64 <<<"$script" | tr -d '\n')
command_id=$(aws ssm send-command --instance-ids "$instance_id" --document-name AWS-RunShellScript \
  --parameters "{\"commands\":[\"echo $encoded | base64 -d | bash\"]}" \
  --query Command.CommandId --output text)

# 새 버전 확인 2분 + 되돌리기 2분 + 이미지 받기를 기다린다 (최대 10분)
status=Pending
for ((i = 0; i < 120; i++)); do
  sleep "${POLL_SECONDS:-5}"
  status=$(aws ssm get-command-invocation --command-id "$command_id" --instance-id "$instance_id" \
    --query Status --output text 2>/dev/null || echo Pending)
  [[ $status == Pending || $status == InProgress || $status == Delayed ]] || break
done

aws ssm get-command-invocation --command-id "$command_id" --instance-id "$instance_id" \
  --query StandardOutputContent --output text || true
[[ $status == Success ]] || fail "배포 실패 ($status). 자세한 로그: AWS 콘솔 > Systems Manager > Run Command > $command_id"
echo "배포 완료: $DEPLOY_ENV"
