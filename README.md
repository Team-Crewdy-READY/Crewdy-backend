# Crewdy-toeic-backend

토익 학습 앱의 서버. Java 21, Spring Boot 4.2, MySQL 9.7.

규칙과 명세는 [Crewdy-toeic-docs](https://github.com/team-study-READY/Crewdy-toeic-docs)에 있다. 이슈도 그곳에 올린다. 폴더는 [코드컨벤션_BE](https://github.com/team-study-READY/Crewdy-toeic-docs/blob/develop/docs/05-convention/코드컨벤션_BE.md) 1장을 따르고, 도메인 폴더는 첫 코드와 함께 만든다.

## 실행

Java 21과 Docker가 필요하다. `.env.example`을 `.env`로 복사해 값을 채운다.

```
docker compose up -d --wait
./gradlew bootRun
```

| 주소 | 무엇 |
| --- | --- |
| `localhost:8080/readyz` | 앱이 켜졌는지 |
| `localhost:8081/actuator/health`, `/actuator/prometheus` | 상태와 메트릭. 바깥에 열지 않는다 |

올리기 전에 `./gradlew build`를 돌린다. 테스트는 실제 MySQL을 Docker로 켜서 한다.

## 배포

구조와 순서는 docs 레포의 시스템설계 4-1·4-2에 있다. **키와 비밀번호는 코드에 적지 않는다.** GitHub 환경의 Secrets와 AWS Secrets Manager에만 둔다.

처음 한 번 준비한다. **환경과 제한을 먼저 저장한 뒤에 이 워크플로를 `develop`에 머지한다.** 없는 환경으로 실행하면 승인 규칙이 없는 환경이 저절로 생긴다.

| 어디 | 무엇 |
| --- | --- |
| GitHub 환경 `demo`, `production` | `production`에는 승인자와 `main` 제한을, `demo`에는 `develop`과 `main` 제한을 건다. 둘 다 Secrets `AWS_ACCESS_KEY_ID`, `AWS_SECRET_ACCESS_KEY`, `SERVICE_NAME`. OIDC 권한을 받은 환경에는 `AWS_ROLE_ARN`을 넣는다. 있으면 액세스 키 대신 OIDC로 접속한다 |
| GitHub 레포 변수 | `AWS_REGION`. 준비가 끝나면 `DEPLOY_ENABLED`를 `true`로 |
| ECR 저장소 | `<SERVICE_NAME>-backend` |
| EC2 이름 | `<SERVICE_NAME>-demo-backend`, `<SERVICE_NAME>-production-backend`. 사용자 데이터에 `deploy/ec2-user-data.sh` |
| Secrets Manager | `<SERVICE_NAME>/demo/backend`, `<SERVICE_NAME>/production/backend`. 일반 텍스트로 한 줄에 `KEY=VALUE` 하나 |
| Parameter Store | 비밀이 아닌 설정. `/<SERVICE_NAME>/demo/backend/AI_MODEL`처럼 마지막에 환경 변수의 이름을 쓰고 종류는 String으로 한다. 바꾼 뒤 다시 배포해야 적용된다 |
| EC2의 IAM 역할 | ECR, Secrets Manager, Parameter Store(`ssm:GetParametersByPath`)를 읽는 권한과 SSM 연결 |

- **배포:** `develop`이나 `main`에 머지하면 이미지가 만들어진다. Actions > deploy > Run workflow에서 환경을 고른다. 운영은 브랜치를 `main`으로 고르고 승인을 받는다.
- **실패:** 새 버전이 2분 안에 켜지지 않으면 이전 버전으로 되돌리고 실패로 끝난다.
- **되돌리기:** 앞의 커밋 번호를 적어 다시 배포한다. DB는 되돌아가지 않는다.
- **스크립트 검사:** Linux에서 `bash deploy/test.sh`. CI에서도 돈다.

## 아직 없는 것

로그인과 보안, 오류 응답, `requestId`, API 문서, 첫 마이그레이션은 M1 이슈에서 만든다. **로그인이 들어오기 전에는 바깥에 배포하지 않는다.**
