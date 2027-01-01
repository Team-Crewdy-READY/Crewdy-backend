#!/usr/bin/env bash
# shellcheck disable=SC2034  # ok()가 eval로 쓰는 변수들이다
# 배포 스크립트 검사. 진짜 Docker와 가짜 aws를 쓴다. AWS에는 접속하지 않는다. (Linux, Docker, curl, git 필요)
set -uo pipefail
here=$(cd "$(dirname "$0")" && pwd)
tmp=$(mktemp -d)
id="deploytest$$"
export CONTAINER="$id" NETWORK="$id" HTTP_PORT=${TEST_HTTP_PORT:-18080} MANAGEMENT_PORT=${TEST_MANAGEMENT_PORT:-18081}
export READY_SECONDS=6 LOCK_FILE="$tmp/lock" AWS_REGION=test SPRING_PROFILE=demo SECRET_NAME=test PARAMETER_PATH=/test FAKE="$tmp"
cleanup() {
  docker rm -f "$id" "$id-previous" "$id-mysql" >/dev/null 2>&1
  docker volume rm "$id-mysql" >/dev/null 2>&1
  docker network rm "$id" >/dev/null 2>&1
  docker images "$id/app" --format '{{.Repository}}:{{.Tag}}' | xargs -r docker rmi -f >/dev/null 2>&1
  rm -rf "$tmp"
}
trap cleanup EXIT
failed=0
ok() { if eval "$2"; then echo "ok   $1"; else echo "FAIL $1"; failed=1; fi; }

# 가짜 aws와, 로그인·받기만 건너뛰는 docker
mkdir "$tmp/bin" "$tmp/files"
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
denied() { [ ! -e "$FAKE/$1" ] || { echo "An error occurred (AccessDeniedException): User: arn:aws:iam::1:user/secret-user" >&2; exit 254; }; }
case "$1 $2" in
  "ecr get-login-password") echo x ;;
  "ecr describe-images") denied no-image ;;
  "secretsmanager get-secret-value") [ ! -e "$FAKE/no-secret" ] && cat "$FAKE/secret" ;;
  "ssm get-parameters-by-path") [ ! -e "$FAKE/no-params" ] && cat "$FAKE/params" ;;
  "ec2 describe-instances") denied no-server; cat "$FAKE/instances" ;;
  "ssm send-command") denied no-send; echo cmd-1 ;;
  "ssm get-command-invocation") case "$*" in *StandardOutput*) echo out ;; *)
    # 실제 SSM처럼 보낸 직후의 첫 조회는 실패할 수 있다
    denied no-result
    if [ -e "$FAKE/not-yet" ]; then rm "$FAKE/not-yet"; exit 255; fi
    cat "$FAKE/status" ;; esac ;;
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
  case "$1" in bad) image bad 500 ;; redirect) image redirect 302 ;; none) ;; *) image "$1" 200 ;; esac
  TMPDIR="$tmp/files" IMAGE="$id/app:$1" bash <"$here/run-container.sh" >"$tmp/out" 2>"$tmp/err"
  local rc=$?
  cat "$tmp/out" "$tmp/err" >>"$tmp/all"
  return $rc
}
started() { "$real_docker" inspect -f "{{.State.StartedAt}}" "$id"; }
now() { "$real_docker" inspect -f '{{.Config.Image}} {{.State.Running}}' "$id" 2>/dev/null; }
secret() { printf 'SPRING_DATASOURCE_URL=jdbc:test\nSPRING_PROFILES_ACTIVE=wrong\nTOKEN=top-secret\n' >"$tmp/secret"; }

echo "# run-container.sh"
secret; : >"$tmp/params"
run bad; rc=$?
ok "처음 배포가 실패하면 실패로 끝나고 컨테이너가 남지 않는다" '[ $rc -ne 0 ] && [ -z "$(now)" ]'
run v1; rc=$?
ok "처음 배포" '[ $rc -eq 0 ] && [ "$(now)" = "$id/app:v1 true" ]'
ok "프로필은 비밀값에 적힌 것보다 배포에서 정한 것이 우선이다" '"$real_docker" exec "$id" printenv SPRING_PROFILES_ACTIVE | grep -qx demo'
ok "설정이 하나도 없어도 배포된다" '[ ! -s "$tmp/params" ]'
ok "메모리와 로그 크기에 상한이 있고 서버를 다시 켜면 함께 켜진다" '[ "$("$real_docker" inspect -f "{{.HostConfig.Memory}} {{.HostConfig.RestartPolicy.Name}} {{.HostConfig.LogConfig.Config}}" "$id")" = "1258291200 unless-stopped map[max-file:3 max-size:10m]" ]'
ok "자바는 메모리의 60%까지만 힙으로 쓴다" '"$real_docker" exec "$id" printenv JAVA_TOOL_OPTIONS | grep -qx -- "-XX:MaxRAMPercentage=60"'
ok "관리 포트는 앱의 8081로 이어진다" '"$real_docker" port "$id" 8081 | grep -q ":$MANAGEMENT_PORT\$"'
printf '/test/AI_MODEL\tmodel a=b\n/test/TOKEN\tfrom-params\n' >"$tmp/params"
: >"$tmp/docker.log"; run v2; rc=$?
ok "새 버전으로 바뀌고 이전 것은 남지 않는다" '[ $rc -eq 0 ] && [ "$(now)" = "$id/app:v2 true" ] && ! "$real_docker" container inspect "$id-previous" >/dev/null 2>&1'
ok "옛 이미지를 지운다" '"$real_docker" image inspect "$id/app:v2" >/dev/null 2>&1 && ! "$real_docker" image inspect "$id/app:v1" >/dev/null 2>&1'
ok "Parameter Store의 설정이 환경 변수로 들어간다" '[ "$("$real_docker" exec "$id" printenv AI_MODEL)" = "model a=b" ]'
ok "같은 이름이면 비밀값이 우선이다" '[ "$("$real_docker" exec "$id" printenv TOKEN)" = top-secret ]'
ok "이전 앱을 30초까지 기다려 끈다" 'grep -qx "stop -t 30 $id" "$tmp/docker.log"'
run bad; rc=$?
ok "새 버전이 500이면 실패로 끝나고 이전 버전이 다시 돈다" '[ $rc -ne 0 ] && [ "$(now)" = "$id/app:v2 true" ] && grep -q "되돌렸습니다" "$tmp/out"'
ok "앱 로그는 표준 오류에만 나온다" 'grep -q "GET /readyz" "$tmp/err" && ! grep -q "GET /readyz" "$tmp/out"'
run redirect; rc=$?
ok "새 버전이 200이 아니라 302를 줘도 이전 버전으로 돌아간다" '[ $rc -ne 0 ] && [ "$(now)" = "$id/app:v2 true" ]'
# 지난 배포가 이전 것을 지우기 전에 끊긴 상태: 정상인 지금 것과 이전 것이 함께 있다
image v1 200; "$real_docker" create --name "$id-previous" "$id/app:v1" >/dev/null
run bad; rc=$?
ok "이전 것이 남아 있어도 지금 것이 정상이면 지금 것으로 돌아간다" '[ $rc -ne 0 ] && [ "$(now)" = "$id/app:v2 true" ]'
# 지난 배포가 확인하는 중에 끊긴 상태: 켜지지 않는 새 것과 정상인 이전 것이 함께 있다
image bad 500
"$real_docker" stop -t 1 "$id" >/dev/null; "$real_docker" rename "$id" "$id-previous"
"$real_docker" run -d --name "$id" --network "$id" -p "$HTTP_PORT:8080" "$id/app:bad" >/dev/null
run bad; rc=$?
ok "끊긴 배포 뒤에 또 실패해도 정상이던 버전으로 돌아간다" '[ $rc -ne 0 ] && [ "$(now)" = "$id/app:v2 true" ]'
"$real_docker" stop -t 1 "$id" >/dev/null; "$real_docker" rename "$id" "$id-previous"
run v3; rc=$?
ok "이전 컨테이너만 남아 있어도 배포된다" '[ $rc -eq 0 ] && [ "$(now)" = "$id/app:v3 true" ]'
"$real_docker" exec "$id" sed -i "s/200/500/" /etc/nginx/conf.d/default.conf
run bad; rc=$?
ok "이전 버전도 켜지지 않으면 바로 확인하라고 알린다" '[ $rc -ne 0 ] && grep -q "이전 버전도 켜지지 않습니다" "$tmp/out"'
run v2; before=$(started)
echo '{"a":1}' >"$tmp/secret"; run v1; rc=$?
ok "비밀값의 형식이 다르면 지금 앱을 건드리지 않는다" '[ $rc -ne 0 ] && [ "$(started)" = "$before" ]'
secret; touch "$tmp/no-secret"; run v1; rc=$?; rm "$tmp/no-secret"
ok "비밀값을 읽지 못하면 지금 앱을 건드리지 않는다" '[ $rc -ne 0 ] && [ "$(started)" = "$before" ] && grep -q "비밀값을 읽지 못했습니다" "$tmp/out"'
touch "$tmp/no-params"; run v1; rc=$?; rm "$tmp/no-params"
ok "설정을 읽지 못하면 지금 앱을 건드리지 않는다" '[ $rc -ne 0 ] && [ "$(started)" = "$before" ] && grep -q "Parameter Store" "$tmp/out"'
run none; rc=$?
ok "이미지가 없으면 지금 앱을 건드리지 않는다" '[ $rc -ne 0 ] && [ "$(started)" = "$before" ]'
( flock 8; IMAGE="$id/app:v1" bash "$here/run-container.sh" >"$tmp/out" 2>&1 ) 8>"$tmp/lock"; rc=$?
ok "배포가 겹치면 뒤의 것이 멈춘다" '[ $rc -ne 0 ] && grep -q "진행 중" "$tmp/out" && [ "$(started)" = "$before" ]'
ok "비밀값을 적은 임시 파일이 남지 않는다" '[ -z "$(ls -A "$tmp/files")" ]'
ok "비밀값이 출력에 없다" 'grep -q "되돌렸습니다" "$tmp/all" && ! grep -q top-secret "$tmp/all"'

echo "# demo-mysql.sh"
db="$id-mysql"
# $1: DB 주소, $2: 계정, $3: 비밀번호
db_secret() { printf 'SPRING_DATASOURCE_URL=%s\r\nSPRING_DATASOURCE_USERNAME=%s\r\nSPRING_DATASOURCE_PASSWORD=%s\r\n' "$1" "$2" "$3" >"$tmp/secret"; }
db_run() {
  CONTAINER="$db" VOLUME="$db" bash "$here/demo-mysql.sh" "${1-team-x}" "${2-test}" >"$tmp/out" 2>&1
  local rc=$?
  cat "$tmp/out" >>"$tmp/db-all"
  return $rc
}
# 앱처럼 같은 네트워크의 다른 컨테이너에서 mysql이라는 이름으로 접속한다
sql() { "$real_docker" run --rm --network "$id" -e MYSQL_PWD="$pw" mysql:9.7 mysql -hmysql -uapp toeic_demo -Ne "$1" 2>/dev/null; }
db_none() { ! "$real_docker" container inspect "$db" >/dev/null 2>&1 && ! "$real_docker" volume inspect "$db" >/dev/null 2>&1; }
db_started() { "$real_docker" inspect -f '{{.State.StartedAt}}' "$db"; }
# 위에서 이름을 덮어쓰므로 기본값은 따로 본다. 다르면 앱이 DB를 찾지 못한다
default_network() { grep -o '^NETWORK=${NETWORK:-[^}]*}' "$here/$1"; }
ok "네트워크의 기본값이 앱과 같다" '[ -n "$(default_network demo-mysql.sh)" ] && [ "$(default_network demo-mysql.sh)" = "$(default_network run-container.sh)" ]'
url=jdbc:mysql://mysql:3306/toeic_demo; pw='p@ss $w=0"rd'
: >"$tmp/docker.log"; : >"$tmp/aws.log"
for bad in "jdbc:mysql://mysql:3306/toeic|app|$pw|DB 이름이 _demo로" "jdbc:mysql://mysql:3306/toeic_demo2|app|$pw|DB 이름이 _demo로" \
  "jdbc:mysql://rds.example.com:3306/toeic_demo|app|$pw|형식이 아닙니다" "|app|$pw|형식이 아닙니다" \
  "$url||$pw|비어 있습니다" "$url|app||비어 있습니다" "$url|root|$pw|root를 쓸 수 없습니다" \
  "$url|app|a'b|작은따옴표" "$url|app|a\\b|작은따옴표"; do
  IFS='|' read -r u n p message <<<"$bad"
  db_secret "$u" "$n" "$p"; db_run; rc=$?
  ok "멈추고 아무것도 만들지 않는다: 주소 '$u', 계정 '$n', 비밀번호 '$p'" '[ $rc -ne 0 ] && grep -q "$message" "$tmp/out" && db_none'
done
db_secret "$url" app "$pw"
touch "$tmp/no-secret"; db_run; rc=$?; rm "$tmp/no-secret"
ok "비밀값을 읽지 못하면 아무것도 만들지 않는다" '[ $rc -ne 0 ] && grep -q "비밀값을 읽지 못했습니다" "$tmp/out" && db_none'
db_run "" test; rc=$?; db_run team-x ""; rc2=$?
ok "서비스 이름이나 리전이 없으면 멈춘다" '[ $rc -ne 0 ] && [ $rc2 -ne 0 ] && db_none'
"$real_docker" rm -f "$id" >/dev/null; "$real_docker" network rm "$id" >/dev/null   # 앱을 배포한 적이 없는 새 서버
db_run; rc=$?
ok "네트워크도 없는 새 서버에서 처음 켜면 앱의 계정으로 접속된다" '[ $rc -eq 0 ] && sql "create table t (a varchar(9)); insert into t values (\"가\")" && [ "$(sql "select a from t")" = 가 ]'
ok "시연의 비밀값만 읽는다" 'grep -q -- "--secret-id team-x/demo/backend --region test --query SecretString --output text" "$tmp/aws.log" && ! grep -q production "$tmp/aws.log"'
ok "바깥에 포트를 열지 않는다" '[ "$("$real_docker" inspect -f "{{.HostConfig.PortBindings}} {{.HostConfig.PublishAllPorts}}" "$db")" = "map[] false" ]'
ok "메모리와 로그 크기에 상한이 있고 서버를 다시 켜면 함께 켜진다" '"$real_docker" inspect -f "{{.HostConfig.Memory}} {{.HostConfig.RestartPolicy.Name}} {{.HostConfig.LogConfig.Config}}" "$db" | grep -q "^629145600 unless-stopped .*max-size:10m"'
before=$(db_started); db_run; rc=$?
ok "두 번 실행해도 다시 켜지지 않고 데이터가 남는다" '[ $rc -eq 0 ] && [ "$(db_started)" = "$before" ] && [ "$(sql "select a from t")" = 가 ]'
WAIT_SECONDS=0 db_run; rc=$?
ok "시간 안에 켜지지 않으면 실패로 끝난다" '[ $rc -ne 0 ] && grep -q "안에 켜지지 않았습니다" "$tmp/out"'
secret; run v1; rc=$?
ok "앱을 배포해도 MySQL은 그대로다" '[ $rc -eq 0 ] && [ "$(db_started)" = "$before" ] && [ "$(sql "select a from t")" = 가 ]'
"$real_docker" stop "$db" >/dev/null; db_secret "$url" app "$pw"; db_run; rc=$?
ok "꺼져 있으면 다시 켠다" '[ $rc -eq 0 ] && [ "$(sql "select a from t")" = 가 ]'
db_secret "$url" app new-secret; db_run; rc=$?
ok "비밀값의 비밀번호만 바꾸면 까닭을 알리고 멈춘다" '[ $rc -ne 0 ] && grep -q "이미 만든 DB에는 적용되지 않습니다" "$tmp/out"'
db_secret "${url%_demo}2_demo" app "$pw"; db_run; rc=$?
ok "비밀값의 DB 이름만 바꿔도 까닭을 알리고 멈춘다" '[ $rc -ne 0 ] && grep -q "이미 만든 DB에는 적용되지 않습니다" "$tmp/out"'
root_pw=$("$real_docker" exec "$db" printenv MYSQL_ROOT_PASSWORD)
"$real_docker" logs "$db" >"$tmp/db-log" 2>&1
ok "비밀번호가 출력, 명령 인자, MySQL 로그에 없다" '[ -n "$root_pw" ] && grep -q "run -d --name $db" "$tmp/docker.log" && ! grep -qF -e "$pw" -e new-secret -e "$root_pw" "$tmp/db-all" "$tmp/docker.log" "$tmp/db-log"'
"$real_docker" rm -f "$db" >/dev/null; db_secret "$url" app "$pw"; db_run; rc=$?
ok "컨테이너를 지우고 다시 만들어도 데이터가 남는다" '[ $rc -eq 0 ] && [ "$(sql "select a from t")" = 가 ]'

echo "# deploy.sh"
export SERVICE_NAME=team-x REGISTRY=reg POLL_SECONDS=0
COMMIT=$(printf 'a%.0s' {1..40}); export COMMIT
printf '#!/bin/sh\n[ "$TZ $1" = "Asia/Seoul +%%H%%M" ] || exit 9\ncat "$FAKE/time"\n' >"$tmp/bin/date"; chmod +x "$tmp/bin/date"
echo 1200 >"$tmp/time"; echo i-1 >"$tmp/instances"; echo Success >"$tmp/status"
dep() { : >"$tmp/aws.log"; DEPLOY_ENV=$1 URGENT=${2:-false} bash "$here/deploy.sh" >"$tmp/out" 2>&1; }
sent() { grep -q "ssm send-command" "$tmp/aws.log"; }
body() { grep -o 'echo [A-Za-z0-9+/=]* |' "$tmp/aws.log" | cut -d' ' -f2 | base64 -d; }
has() { grep -qx -- "$1" <<<"$body"; }
touch "$tmp/not-yet"; dep production; rc=$?; body=$(body)
ok "운영 배포를 보낸다. 보낸 직후의 조회가 실패해도 기다린다" '[ $rc -eq 0 ] && sent && [ ! -e "$tmp/not-yet" ]'
ok "공개 로그에서 서버 번호를 가린다" 'grep -qx "::add-mask::i-1" "$tmp/out"'
ok "이름이 정확히 같고 켜져 있는 서버만 찾는다" 'grep -q "Name=tag:Name,Values=team-x-production-backend Name=instance-state-name,Values=running" "$tmp/aws.log"'
ok "그 커밋의 이미지를 확인한다" 'grep -q -- "--repository-name team-x-backend --image-ids imageTag=$COMMIT" "$tmp/aws.log"'
ok "서버가 받지 못한 명령은 1분 뒤 취소된다" 'grep -q -- "--timeout-seconds 60" "$tmp/aws.log"'
ok "서버의 오류 출력은 가져오지 않는다" '! grep -q StandardErrorContent "$tmp/aws.log"'
ok "운영 서버에 줄 값이 맞고 스크립트의 문법이 맞다" 'has "IMAGE=reg/team-x-backend:$COMMIT" && has SPRING_PROFILE=prod && has SECRET_NAME=team-x/production/backend && has PARAMETER_PATH=/team-x/production/backend && has AWS_REGION=test && bash -n <<<"$body"'
dep demo; body=$(body)
ok "시연은 시연의 프로필과 비밀값을 쓴다" 'has SPRING_PROFILE=demo && has SECRET_NAME=team-x/demo/backend && has PARAMETER_PATH=/team-x/demo/backend && grep -q "Values=team-x-demo-backend " "$tmp/aws.log"'
for s in InProgress Delayed; do
  echo "$s" >"$tmp/status"; dep demo; rc=$?
  ok "${s}에서 끝나지 않으면 120번(10분)까지 물어보고 실패로 끝난다" '[ $rc -ne 0 ] && grep -q "$s" "$tmp/out" && [ "$(grep -c -- "--query Status " "$tmp/aws.log")" -eq 120 ]'
done
echo Failed >"$tmp/status"; dep demo; rc=$?
ok "서버에서 실패하면 실패로 끝난다" '[ $rc -ne 0 ] && sent'
echo Success >"$tmp/status"; touch "$tmp/no-result"; dep demo; rc=$?; rm "$tmp/no-result"
ok "결과를 조회하지 못하면 까닭을 보이고 실패로 끝난다" '[ $rc -ne 0 ] && grep -q "결과를 확인하지 못했습니다 (AccessDeniedException)" "$tmp/out" && ! grep -q secret-user "$tmp/out"'
: >"$tmp/instances"; dep demo; rc=$?
ok "켜진 서버가 없으면 보내지 않는다" '[ $rc -ne 0 ] && ! sent'
echo "i-1 i-2" >"$tmp/instances"; dep demo; rc=$?
ok "같은 이름의 서버가 2대면 보내지 않는다" '[ $rc -ne 0 ] && ! sent'
echo i-1 >"$tmp/instances"; touch "$tmp/no-image"; dep demo; rc=$?; rm "$tmp/no-image"
ok "이미지가 없으면 보내지 않는다" '[ $rc -ne 0 ] && ! sent'
ok "AWS 오류는 코드만 보이고 사용자 이름은 보이지 않는다" 'grep -q "(AccessDeniedException)" "$tmp/out" && ! grep -q secret-user "$tmp/out"'
for no in no-server no-send; do
  touch "$tmp/$no"; dep demo; rc=$?; rm "$tmp/$no"
  ok "${no}의 AWS 오류도 코드만 보인다" '[ $rc -ne 0 ] && grep -q "(AccessDeniedException)" "$tmp/out" && ! grep -q secret-user "$tmp/out"'
done
COMMIT=${COMMIT:1} dep demo; rc=$?
ok "커밋이 40자리가 아니면 보내지 않는다" '[ $rc -ne 0 ] && ! sent'
SERVICE_NAME='' dep demo; rc=$?
ok "서비스 이름이 비었으면 보내지 않는다" '[ $rc -ne 0 ] && ! sent'
for t in 2344:0 2345:1 0000:1 0010:1 0011:0; do
  echo "${t%:*}" >"$tmp/time"; dep production; rc=$?
  ok "운영 ${t%:*} → $([ "${t#*:}" = 0 ] && echo 배포 || echo 막음)" "$([ "${t#*:}" = 0 ] && echo '[ $rc -eq 0 ] && sent' || echo '[ $rc -ne 0 ] && ! sent && grep -q "23:45~00:10" "$tmp/out"')"
done
echo 2350 >"$tmp/time"; dep demo; rc=$?
ok "시연은 그 시간에도 배포한다" '[ $rc -eq 0 ] && sent'
dep production true; rc=$?
ok "급하면 그 시간에도 배포한다" '[ $rc -eq 0 ] && sent'

echo "# check-commit.sh"
git init -q "$tmp/git"; cd "$tmp/git" || exit 1
c() { git -c user.name=t -c user.email=t@example.com commit -q --allow-empty -m "$1"; git rev-parse HEAD; }
m=$(c main); git update-ref refs/remotes/origin/main "$m"
d=$(c develop); git update-ref refs/remotes/origin/develop "$d"
x=$(c other)
git checkout -q "$m"; r=$(c release); git update-ref refs/remotes/origin/main "$r"; git checkout -q "$x"
cc() { bash "$here/check-commit.sh" "$@" 2>/dev/null; }
ok "운영: main의 커밋은 된다 (짧은 번호도)" '[ "$(cc production "${m:0:7}")" = "$m" ]'
ok "운영: develop에만 있는 커밋은 막는다" '! cc production "$d"'
git checkout -q "$r"; git -c user.name=t -c user.email=t@example.com merge -q --no-ff -m release "$d"
rel=$(git rev-parse HEAD); git update-ref refs/remotes/origin/main "$rel"; git checkout -q "$x"
ok "운영: 릴리스의 Merge commit은 된다" '[ "$(cc production "$rel")" = "$rel" ]'
ok "운영: 릴리스한 뒤에도 develop의 커밋은 막는다" '! cc production "$d"'
ok "시연: develop의 커밋은 된다" '[ "$(cc demo "$d")" = "$d" ]'
ok "시연: main에만 있는 커밋도 된다" '[ "$(cc demo "$r")" = "$r" ]'
ok "시연: 머지하지 않은 커밋은 막는다" '! cc demo "$x"'
ok "커밋을 비우면 지금 커밋을 본다" '! cc demo "" && git checkout -q "$d" && [ "$(cc demo "")" = "$d" ]'
ok "커밋 번호가 6자리면 막는다" '! cc demo "${d:0:6}"'
ok "커밋 칸에 명령을 넣으면 막는다" '! cc demo "\$(id)" && ! cc demo "--all"'

[ $failed -eq 0 ] && echo "배포 스크립트 검사 통과"
exit $failed
