#!/bin/sh
# compose.yml의 MySQL 컨테이너 안에서 실행한다 (README 「가짜 데이터」)
set -eu
MYSQL_PWD="$MYSQL_PASSWORD" mysql -u"$MYSQL_USER" "$MYSQL_DATABASE" < "$(dirname "$0")/seed.sql"
echo "가짜 데이터를 넣었습니다."
