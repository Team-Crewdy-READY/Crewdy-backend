#!/usr/bin/env bash
# 시연 서버(EC2)에서 처음 한 번 실행: 앱이 쓸 MySQL을 켠다. 여러 번 실행해도 데이터를 지우지 않는다.
# 사용법: sudo bash demo-mysql.sh <SERVICE_NAME> <리전>
# 운영은 RDS를 쓴다. 그래서 시연의 비밀값만 읽고, DB 이름이 _demo로 끝나지 않으면 멈춘다.
set -euo pipefail

SERVICE_NAME=${1:-}
REGION=${2:-}
CONTAINER=${CONTAINER:-mysql}
NETWORK=${NETWORK:-toeic}   # run-container.sh의 앱과 같은 네트워크
VOLUME=${VOLUME:-toeic-mysql}
WAIT_SECONDS=${WAIT_SECONDS:-120}

stop() { echo "$1"; exit 1; }
[[ $SERVICE_NAME =~ ^[a-z0-9-]+$ && -n $REGION ]] || stop "사용법: demo-mysql.sh <SERVICE_NAME> <리전>"

# 1. 앱과 같은 비밀값을 읽는다. 값은 출력하지 않는다
secret=$(aws secretsmanager get-secret-value --secret-id "$SERVICE_NAME/demo/backend" --region "$REGION" \
  --query SecretString --output text | tr -d '\r') ||
  stop "비밀값을 읽지 못했습니다. 이름과 서버의 IAM 역할을 확인하세요."
value() { sed -n "s/^$1=//p" <<<"$secret" | tail -n 1; }   # 두 번 적혀 있으면 docker처럼 뒤의 것을 쓴다
url=$(value SPRING_DATASOURCE_URL)
MYSQL_USER=$(value SPRING_DATASOURCE_USERNAME)
MYSQL_PASSWORD=$(value SPRING_DATASOURCE_PASSWORD)

[[ $url =~ ^jdbc:mysql://mysql:3306/([A-Za-z0-9_]+)(\?.*)?$ ]] ||
  stop "SPRING_DATASOURCE_URL이 jdbc:mysql://mysql:3306/<DB 이름> 형식이 아닙니다."
MYSQL_DATABASE=${BASH_REMATCH[1]}
[[ $MYSQL_DATABASE == *_demo ]] || stop "DB 이름이 _demo로 끝나지 않습니다. 시연 DB가 아니어서 멈춥니다."
[[ -n $MYSQL_USER && -n $MYSQL_PASSWORD ]] ||
  stop "SPRING_DATASOURCE_USERNAME이나 SPRING_DATASOURCE_PASSWORD가 비어 있습니다."
[[ $MYSQL_USER != root ]] || stop "앱의 계정으로 root를 쓸 수 없습니다."

# MySQL 이미지가 값을 SQL에 그대로 넣는다. 처음 켜기가 깨지거나 다른 비밀번호로 저장된다
[[ $MYSQL_USER$MYSQL_PASSWORD != *[\'\\]* ]] || stop "계정과 비밀번호에 작은따옴표(')와 역슬래시(\\)는 쓸 수 없습니다."

# 2. 컨테이너가 있으면 켜기만 한다. 없으면 만든다. 바깥에 포트를 열지 않는다(-p 없음)
docker network inspect "$NETWORK" >/dev/null 2>&1 || docker network create "$NETWORK" >/dev/null
if docker container inspect "$CONTAINER" >/dev/null 2>&1; then
  docker start "$CONTAINER" >/dev/null
else
  # root는 컨테이너 안에서만 접속한다. 이미지가 만들게 하면 로그에 찍히므로 여기서 만든다
  MYSQL_ROOT_PASSWORD=$(head -c 24 /dev/urandom | base64)
  # 값은 명령 인자에 드러나지 않게 이름만 넘긴다
  export MYSQL_DATABASE MYSQL_USER MYSQL_PASSWORD MYSQL_ROOT_PASSWORD
  # performance_schema를 끄면 메모리가 약 456MB에서 210MB로 준다
  docker run -d --name "$CONTAINER" --network "$NETWORK" --network-alias mysql --restart unless-stopped \
    --stop-timeout 60 --memory 600m \
    --log-opt max-size=10m --log-opt max-file=3 \
    -v "$VOLUME:/var/lib/mysql" \
    -e MYSQL_DATABASE -e MYSQL_USER -e MYSQL_PASSWORD -e MYSQL_ROOT_PASSWORD -e MYSQL_ROOT_HOST=localhost \
    mysql:9.7 --character-set-server=utf8mb4 --default-time-zone=+00:00 --performance-schema=OFF >/dev/null ||
    stop "MySQL 컨테이너를 만들지 못했습니다."
fi

# 3. 앱의 계정으로 로그인해 확인한다. mysqladmin ping은 비밀번호가 틀려도 성공한다
export MYSQL_PWD=$MYSQL_PASSWORD
end=$((SECONDS + WAIT_SECONDS))
while ((SECONDS < end)); do
  if out=$(docker exec -e MYSQL_PWD "$CONTAINER" \
    mysql -h127.0.0.1 -u"$MYSQL_USER" "$MYSQL_DATABASE" -e 'select 1' 2>&1); then
    echo "MySQL이 켜졌습니다: $MYSQL_DATABASE"
    exit 0
  fi
  case $out in *"ERROR 1045"* | *"ERROR 1044"* | *"ERROR 1049"*)
    stop "MySQL은 켜졌지만 로그인하지 못했습니다. DB를 만든 뒤 비밀값의 계정, 비밀번호, DB 이름을 바꿨는지 확인하세요. 비밀값을 바꿔도 이미 만든 DB에는 적용되지 않습니다. 데이터는 그대로입니다." ;;
  esac
  sleep 2
done
stop "MySQL이 ${WAIT_SECONDS}초 안에 켜지지 않았습니다. docker logs $CONTAINER 로 확인하세요."
