#!/usr/bin/env bash
# GitHub Actions에서 실행: 서버를 찾아 run-container.sh를 SSM으로 보내고 끝날 때까지 기다린다.
# 쓰는 값: DEPLOY_ENV(demo|production), COMMIT, SERVICE_NAME, REGISTRY, AWS_REGION, URGENT(true|false)
set -euo pipefail
cd "$(dirname "$0")"

fail() { echo "::error::$1"; exit 1; }

# AWS의 오류에는 계정과 사용자 이름이 들어 있다. 로그가 공개라서 오류 코드만 보인다
errors=$(mktemp)
trap 'rm -f "$errors"' EXIT
aws_quiet() {
  aws "$@" 2>"$errors" && return 0
  echo "AWS 오류 $(grep -oE '\([A-Za-z.]+\)' "$errors" | head -n 1)" >&2
  return 1
}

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
aws_quiet ecr describe-images --repository-name "$repository" --image-ids "imageTag=$COMMIT" >/dev/null ||
  fail "이 커밋의 이미지가 없습니다. image 워크플로가 끝났는지 확인하세요."

# 여러 팀이 한 계정을 쓰므로 이름이 정확히 같은 서버가 1대일 때만 배포한다
instance_id=$(aws_quiet ec2 describe-instances \
  --filters "Name=tag:Name,Values=$SERVICE_NAME-$DEPLOY_ENV-backend" "Name=instance-state-name,Values=running" \
  --query "Reservations[].Instances[].InstanceId" --output text) || fail "서버를 찾지 못했습니다. 배포 키의 권한을 확인하세요."
count=$(wc -w <<<"$instance_id")
((count == 1)) || fail "켜져 있는 $DEPLOY_ENV 서버가 $((count))대입니다. 1대여야 합니다. 시연 서버라면 켰는지 확인하세요."
echo "::add-mask::$instance_id"

script=$(
  printf '%s=%q\n' \
    IMAGE "$REGISTRY/$repository:$COMMIT" \
    SECRET_NAME "$SERVICE_NAME/$DEPLOY_ENV/backend" \
    PARAMETER_PATH "/$SERVICE_NAME/$DEPLOY_ENV/backend" \
    SPRING_PROFILE "$profile" \
    AWS_REGION "$AWS_REGION"
  cat run-container.sh
)
encoded=$(base64 <<<"$script" | tr -d '\n')
# 서버가 1분 안에 받지 못하면 취소한다. 나중에 뒤늦게 배포되지 않게 한다
command_id=$(aws_quiet ssm send-command --instance-ids "$instance_id" --document-name AWS-RunShellScript --timeout-seconds 60 \
  --parameters "{\"commands\":[\"echo $encoded | base64 -d | bash\"]}" \
  --query Command.CommandId --output text) || fail "서버에 명령을 보내지 못했습니다. 배포 키의 권한과 서버의 SSM 연결을 확인하세요."

# 새 버전 확인 2분 + 되돌리기 2분 + 이미지 받기를 기다린다 (최대 10분)
status=Pending
for ((i = 0; i < 120; i++)); do
  sleep "${POLL_SECONDS:-5}"
  # 보낸 직후의 조회는 실패할 수 있어 다시 묻는다
  status=$(aws ssm get-command-invocation --command-id "$command_id" --instance-id "$instance_id" \
    --query Status --output text 2>"$errors") || status=Unknown
  [[ $status == Unknown || $status == Pending || $status == InProgress || $status == Delayed ]] || break
done
[[ $status != Unknown ]] ||
  fail "배포 결과를 확인하지 못했습니다 $(grep -oE '\([A-Za-z.]+\)' "$errors" | head -n 1). 배포는 됐을 수 있습니다. 배포 키에 ssm:GetCommandInvocation 권한이 있는지 보고, 결과는 AWS 콘솔 > Systems Manager > Run Command > $command_id 에서 확인하세요."

aws ssm get-command-invocation --command-id "$command_id" --instance-id "$instance_id" \
  --query StandardOutputContent --output text 2>/dev/null || true
[[ $status == Success ]] || fail "배포 실패 ($status). 자세한 로그: AWS 콘솔 > Systems Manager > Run Command > $command_id"
echo "배포 완료: $DEPLOY_ENV"
