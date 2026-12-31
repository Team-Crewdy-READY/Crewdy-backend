#!/usr/bin/env bash
# shellcheck disable=SC2034  # ok()가 eval로 쓰는 변수들이다
# 배포 스크립트 검사. 진짜 Docker와 가짜 aws를 쓴다. AWS에는 접속하지 않는다. (Linux, Docker, curl, git 필요)
set -uo pipefail
here=$(cd "$(dirname "$0")" && pwd)
tmp=$(mktemp -d)
id="deploytest$$"
export CONTAINER="$id" NETWORK="$id" HTTP_PORT=${TEST_HTTP_PORT:-18080} MANAGEMENT_PORT=${TEST_MANAGEMENT_PORT:-18081}
export READY_TRIES=3 LOCK_FILE="$tmp/lock" AWS_REGION=test SPRING_PROFILE=demo SECRET_NAME=test FAKE="$tmp"
cleanup() {
  docker rm -f "$id" "$id-previous" >/dev/null 2>&1
  docker network rm "$id" >/dev/null 2>&1
  docker images "$id/app" --format '{{.Repository}}:{{.Tag}}' | xargs -r docker rmi -f >/dev/null 2>&1
  rm -rf "$tmp"
}
trap cleanup EXIT
failed=0
ok() { if eval "$2"; then echo "ok   $1"; else echo "FAIL $1"; failed=1; fi; }

# 가짜 aws와, 로그인·받기만 건너뛰는 docker
mkdir "$tmp/bin"
real_docker=$(command -v docker)
cat >"$tmp/bin/docker" <<SH
#!/usr/bin/env bash
case "\$1" in login) cat >/dev/null; exit 0 ;; pull) exec "$real_docker" image inspect "\${@: -1}" ;; esac
echo "\$*" >>"$tmp/docker.log"
exec "$real_docker" "\$@"
SH
cat >"$tmp/bin/aws" <<'SH'
#!/usr/bin/env bash
echo "$*" >>"$FAKE/aws.log"
case "$1 $2" in
  "ecr get-login-password") echo x ;;
  "ecr describe-images") [ ! -e "$FAKE/no-image" ] ;;
  "secretsmanager get-secret-value") cat "$FAKE/secret" ;;
  "ec2 describe-instances") cat "$FAKE/instances" ;;
  "ssm send-command") echo cmd-1 ;;
  "ssm get-command-invocation") case "$*" in *StandardOutput*) echo out ;; *) cat "$FAKE/status" ;; esac ;;
  *) exit 9 ;;
esac
SH
chmod +x "$tmp/bin/"*
export PATH="$tmp/bin:$PATH"

# /readyz에 200이나 500을 주는 작은 이미지
image() {
  mkdir -p "$tmp/$1"
  echo "server { listen 8080; listen 8081; location /readyz { return $2; } }" >"$tmp/$1/default.conf"
  printf 'FROM nginx:alpine\nCOPY default.conf /etc/nginx/conf.d/default.conf\n' >"$tmp/$1/Dockerfile"
  "$real_docker" build -q -t "$id/app:$1" "$tmp/$1" >/dev/null || { echo "시험 이미지를 만들지 못함"; exit 1; }
}
# 배포가 성공하면 옛 이미지를 지우므로 쓰기 직전에 만든다
run() {
  case "$1" in bad) image bad 500 ;; none) ;; *) image "$1" 200 ;; esac
  IMAGE="$id/app:$1" bash "$here/run-container.sh" >"$tmp/out" 2>"$tmp/err"
}
now() { "$real_docker" inspect -f '{{.Config.Image}} {{.State.Running}}' "$id" 2>/dev/null; }
secret() { printf 'SPRING_DATASOURCE_URL=jdbc:test\nSPRING_PROFILES_ACTIVE=wrong\nTOKEN=top-secret\n' >"$tmp/secret"; }

echo "# run-container.sh"
secret
run bad; rc=$?
ok "처음 배포가 실패하면 실패로 끝나고 컨테이너가 남지 않는다" '[ $rc -ne 0 ] && [ -z "$(now)" ]'
run v1; rc=$?
ok "처음 배포" '[ $rc -eq 0 ] && [ "$(now)" = "$id/app:v1 true" ]'
ok "프로필은 비밀값에 적힌 것보다 배포에서 정한 것이 우선이다" '"$real_docker" exec "$id" printenv SPRING_PROFILES_ACTIVE | grep -qx demo'
: >"$tmp/docker.log"; run v2; rc=$?
ok "새 버전으로 바뀌고 이전 것은 남지 않는다" '[ $rc -eq 0 ] && [ "$(now)" = "$id/app:v2 true" ] && ! "$real_docker" container inspect "$id-previous" >/dev/null 2>&1'
ok "이전 앱을 30초까지 기다려 끈다" 'grep -qx "stop -t 30 $id" "$tmp/docker.log"'
run bad; rc=$?
ok "새 버전이 500이면 실패로 끝나고 이전 버전이 다시 돈다" '[ $rc -ne 0 ] && [ "$(now)" = "$id/app:v2 true" ] && grep -q "되돌렸습니다" "$tmp/out"'
echo '{"a":1}' >"$tmp/secret"; run v1; rc=$?
ok "비밀값의 형식이 다르면 지금 앱을 건드리지 않는다" '[ $rc -ne 0 ] && [ "$(now)" = "$id/app:v2 true" ]'
secret; run none; rc=$?
ok "이미지가 없으면 지금 앱을 건드리지 않는다" '[ $rc -ne 0 ] && [ "$(now)" = "$id/app:v2 true" ]'
( flock 8; IMAGE="$id/app:v1" bash "$here/run-container.sh" >"$tmp/out" 2>&1 ) 8>"$tmp/lock"; rc=$?
ok "배포가 겹치면 뒤의 것이 멈춘다" '[ $rc -ne 0 ] && grep -q "진행 중" "$tmp/out" && [ "$(now)" = "$id/app:v2 true" ]'
ok "비밀값이 출력에 없다" '! grep -rq top-secret "$tmp/out" "$tmp/err"'

echo "# deploy.sh"
export SERVICE_NAME=team-x REGISTRY=reg POLL_SECONDS=0
COMMIT=$(printf 'a%.0s' {1..40}); export COMMIT
printf '#!/bin/sh\ncat "$FAKE/time"\n' >"$tmp/bin/date"; chmod +x "$tmp/bin/date"
echo 1200 >"$tmp/time"; echo i-1 >"$tmp/instances"; echo Success >"$tmp/status"
dep() { : >"$tmp/aws.log"; DEPLOY_ENV=$1 URGENT=${2:-false} bash "$here/deploy.sh" >"$tmp/out" 2>&1; }
sent() { grep -q "ssm send-command" "$tmp/aws.log"; }
dep production; rc=$?
ok "운영 배포를 보낸다" '[ $rc -eq 0 ] && sent && grep -q "Values=team-x-production-backend" "$tmp/aws.log"'
body=$(grep -o 'echo [A-Za-z0-9+/=]* |' "$tmp/aws.log" | cut -d' ' -f2 | base64 -d)
ok "서버에 줄 값이 맞고 스크립트의 문법이 맞다" 'grep -qx "SPRING_PROFILE=prod" <<<"$body" && grep -qx "SECRET_NAME=team-x/production/backend" <<<"$body" && bash -n <<<"$body"'
echo Failed >"$tmp/status"; dep demo; rc=$?
ok "서버에서 실패하면 실패로 끝난다" '[ $rc -ne 0 ] && sent'
echo Success >"$tmp/status"; : >"$tmp/instances"; dep demo; rc=$?
ok "켜진 서버가 없으면 보내지 않는다" '[ $rc -ne 0 ] && ! sent'
echo "i-1 i-2" >"$tmp/instances"; dep demo; rc=$?
ok "같은 이름의 서버가 2대면 보내지 않는다" '[ $rc -ne 0 ] && ! sent'
echo i-1 >"$tmp/instances"; touch "$tmp/no-image"; dep demo; rc=$?; rm "$tmp/no-image"
ok "이미지가 없으면 보내지 않는다" '[ $rc -ne 0 ] && ! sent'
for t in 2344:0 2345:1 0000:1 0010:1 0011:0; do
  echo "${t%:*}" >"$tmp/time"; dep production; rc=$?
  ok "운영 ${t%:*} → $([ "${t#*:}" = 0 ] && echo 배포 || echo 막음)" '[ $((rc != 0)) -eq '"${t#*:}"' ]'
done
echo 2350 >"$tmp/time"; dep production true; rc=$?
ok "급하면 그 시간에도 배포한다" '[ $rc -eq 0 ] && sent'

echo "# check-commit.sh"
git init -q "$tmp/git"; cd "$tmp/git" || exit 1
c() { git -c user.name=t -c user.email=t@example.com commit -q --allow-empty -m "$1"; git rev-parse HEAD; }
m=$(c main); git update-ref refs/remotes/origin/main "$m"
d=$(c develop); git update-ref refs/remotes/origin/develop "$d"
x=$(c other)
cc() { bash "$here/check-commit.sh" "$@" 2>/dev/null; }
ok "운영: main의 커밋은 된다 (짧은 번호도)" '[ "$(cc production "${m:0:7}")" = "$m" ]'
ok "운영: develop에만 있는 커밋은 막는다" '! cc production "$d"'
ok "시연: develop의 커밋은 된다" '[ "$(cc demo "$d")" = "$d" ]'
ok "시연: 머지하지 않은 커밋은 막는다" '! cc demo "$x"'
ok "커밋을 비우면 지금 커밋을 본다" '! cc demo "" && git checkout -q "$d" && [ "$(cc demo "")" = "$d" ]'
ok "커밋 칸에 명령을 넣으면 막는다" '! cc demo "\$(id)" && ! cc demo "--all"'

[ $failed -eq 0 ] && echo "배포 스크립트 검사 통과"
exit $failed
