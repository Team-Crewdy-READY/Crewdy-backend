#!/usr/bin/env bash
# 서버(EC2)에서 실행: 새 이미지로 컨테이너를 바꾸고, 켜지지 않으면 이전 컨테이너로 되돌린다.
# IMAGE, SECRET_NAME, PARAMETER_PATH, SPRING_PROFILE, AWS_REGION은 deploy.sh가 앞에 붙여 준다.
# 표준 출력은 공개된 Actions 로그에 나온다. 앱 로그와 자세한 오류는 표준 오류(>&2)로만 보낸다.
set -euo pipefail

CONTAINER=${CONTAINER:-backend}
PREVIOUS="$CONTAINER-previous"
NETWORK=${NETWORK:-toeic}          # 시연 서버의 MySQL도 이 네트워크에 둔다
HTTP_PORT=${HTTP_PORT:-8080}
MANAGEMENT_PORT=${MANAGEMENT_PORT:-8081}   # 보안 그룹에서 모니터링 서버만 받는다
MEMORY=${MEMORY:-1200m}
READY_SECONDS=${READY_SECONDS:-120}   # 새 버전이 켜지기를 기다리는 시간

exists() { docker container inspect "$1" >/dev/null 2>&1; }

# 200만 정상으로 본다 (아키텍처 9-2)
ready() { [[ $(curl -s -m 3 -o /dev/null -w '%{http_code}' "http://localhost:$HTTP_PORT/readyz") == 200 ]]; }

wait_ready() {
  local end=$((SECONDS + READY_SECONDS))
  while ((SECONDS < end)); do
    if ready; then return 0; fi
    sleep 2
  done
  return 1
}

# 두 배포가 겹치지 않게 한다
exec 9>"${LOCK_FILE:-/var/lock/toeic-deploy.lock}"
flock -n 9 || { echo "다른 배포가 진행 중입니다."; exit 1; }

# 1. 앱을 멈추기 전에 이미지와 비밀값을 먼저 받는다. 여기서 실패하면 지금 앱은 그대로 돈다
env_file=$(mktemp)   # 만든 계정만 읽을 수 있다
trap 'rm -f "$env_file"' EXIT

aws ecr get-login-password --region "$AWS_REGION" |
  docker login --username AWS --password-stdin "${IMAGE%%/*}" >/dev/null 2>&1 ||
  { echo "ECR에 로그인하지 못했습니다. 서버의 IAM 역할을 확인하세요."; exit 1; }
docker pull --quiet "$IMAGE" >/dev/null || { echo "이미지를 받지 못했습니다."; exit 1; }

# 비밀이 아닌 설정은 Parameter Store에서 받는다. 이름의 마지막 부분이 환경 변수의 이름이다. 하나도 없으면 빈 채로 넘어간다
aws ssm get-parameters-by-path --path "$PARAMETER_PATH" --region "$AWS_REGION" \
  --query 'Parameters[].[Name,Value]' --output text |
  awk -F'\t' 'NF == 2 { sub(/.*\//, "", $1); print $1 "=" $2 }' >"$env_file" ||
  { echo "설정을 읽지 못했습니다. 서버의 IAM 역할에 Parameter Store를 읽는 권한이 있는지 확인하세요."; exit 1; }

# 비밀값은 뒤에 붙인다. 같은 이름이 있으면 비밀값이 우선이다
aws secretsmanager get-secret-value --secret-id "$SECRET_NAME" --region "$AWS_REGION" \
  --query SecretString --output text | tr -d '\r' >>"$env_file" ||
  { echo "비밀값을 읽지 못했습니다. 이름과 서버의 IAM 역할을 확인하세요."; exit 1; }
grep -q '^SPRING_DATASOURCE_URL=.' "$env_file" ||
  { echo "비밀값이 KEY=VALUE 형식이 아니거나 SPRING_DATASOURCE_URL이 없습니다."; exit 1; }

docker network inspect "$NETWORK" >/dev/null 2>&1 || docker network create "$NETWORK" >/dev/null

# 2. 이전 컨테이너는 지우지 않고 이름만 바꿔 둔다
if exists "$CONTAINER"; then
  # 둘 다 있으면 지난 배포가 중간에 끊긴 것이다. 지금 것이 멀쩡할 때만 지금 것을 되돌릴 대상으로 삼는다
  if exists "$PREVIOUS" && ready; then docker rm -f "$PREVIOUS" >/dev/null; fi
  # 처리하던 제출과 AI 분석이 끝나도록 30초까지 기다린다
  docker stop -t 30 "$CONTAINER" >/dev/null
  if exists "$PREVIOUS"; then docker rm "$CONTAINER" >/dev/null; else docker rename "$CONTAINER" "$PREVIOUS"; fi
fi

# 3. 새 컨테이너를 켜고 확인한다. 프로필은 비밀값보다 여기서 준 것이 우선이다
if docker run -d --name "$CONTAINER" --network "$NETWORK" --restart unless-stopped \
  --stop-timeout 30 --memory "$MEMORY" \
  --log-opt max-size=10m --log-opt max-file=3 \
  -p "$HTTP_PORT:8080" -p "$MANAGEMENT_PORT:8081" \
  --env-file "$env_file" -e SPRING_PROFILES_ACTIVE="$SPRING_PROFILE" \
  -e JAVA_TOOL_OPTIONS=-XX:MaxRAMPercentage=60 \
  "$IMAGE" >/dev/null && wait_ready; then
  if exists "$PREVIOUS"; then docker rm -f "$PREVIOUS" >/dev/null; fi
  # 이 앱의 옛 이미지만 지운다. 되돌릴 때는 ECR에서 다시 받는다
  docker images "${IMAGE%:*}" --format '{{.Repository}}:{{.Tag}}' | grep -vxF "$IMAGE" |
    xargs -r docker rmi >/dev/null 2>&1 || true
  echo "새 버전이 켜졌습니다: ${IMAGE##*:}"
  exit 0
fi

# 4. 되돌린다
echo "새 버전이 켜지지 않았습니다. 앱 로그는 AWS 콘솔의 Run Command에서 봅니다."
docker logs --tail 80 "$CONTAINER" >&2 || true
docker rm -f "$CONTAINER" >/dev/null 2>&1 || true
if ! exists "$PREVIOUS"; then
  echo "되돌릴 이전 버전이 없습니다."
  exit 1
fi
docker rename "$PREVIOUS" "$CONTAINER"
if docker start "$CONTAINER" >/dev/null && wait_ready; then
  echo "이전 버전으로 되돌렸습니다."
else
  echo "이전 버전도 켜지지 않습니다. 서버를 바로 확인하세요."
fi
exit 1
