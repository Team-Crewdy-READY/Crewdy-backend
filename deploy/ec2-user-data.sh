#!/bin/bash
# 새 서버(Amazon Linux 2023)의 사용자 데이터에 붙여 넣는다. 처음 켤 때 한 번만 실행된다.
set -eu
dnf install -y docker
systemctl enable --now docker
