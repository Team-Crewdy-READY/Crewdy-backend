# Crewdy-backend

토익 학습 앱의 서버. Java 21, Spring Boot 4.2, MySQL 9.7.

규칙과 명세는 [Crewdy-docs](https://github.com/Team-Crewdy-READY/Crewdy-docs)에 있다. 이슈도 그곳에 올린다. 폴더는 [코드컨벤션_BE](https://github.com/Team-Crewdy-READY/Crewdy-docs/blob/develop/docs/05-convention/코드컨벤션_BE.md) 1장을 따르고, 도메인 폴더는 첫 코드와 함께 만든다.

## 실행

Java 21과 Docker가 필요하다. `.env.example`을 `.env`로 복사해 값을 채운다.

```
docker compose up -d --wait
./gradlew bootRun
```

| 주소 | 무엇 |
| --- | --- |
| `localhost:8080/readyz` | 앱이 켜졌는지 |
| `localhost:8080/swagger-ui.html` | API 명세 화면. 운영(`SPRING_PROFILES_ACTIVE=prod`)에서는 꺼진다 |
| `localhost:8081/actuator/health`, `/actuator/prometheus` | 상태와 메트릭. 바깥에 열지 않는다 |

`./gradlew bootRun`은 프로필을 적지 않으면 `local`로 켠다. **`local`에서는 메일을 보내지 않고 인증번호를 콘솔에 보인다.** IDE로 켤 때는 `SPRING_PROFILES_ACTIVE=local`을 직접 넣는다. `.env`에 적은 프로필은 쓰이지 않는다. 다른 프로필에서는 보내지 않고 경고만 남긴다 (실제 발송은 docs#180).

올리기 전에 `./gradlew build`를 돌린다. 테스트는 실제 MySQL을 Docker로 켜서 한다.

## 로그

`LOKI_URL`을 적으면 로그를 Loki에도 보낸다. [Crewdy-monitoring](https://github.com/Team-Crewdy-READY/Crewdy-monitoring)을 먼저 켜고, Grafana의 Explore에서 응답 헤더 `X-Request-Id`의 값으로 찾는다.

```
{app="toeic"} | json | requestId="요청 번호"
```

- 세어서 쓰는 로그는 `LogEvent`와 `addKeyValue`로 남긴다. 함께 남길 값과 넣지 않는 값은 docs의 [아키텍처](https://github.com/Team-Crewdy-READY/Crewdy-docs/blob/develop/docs/01-overview/아키텍처.md) 5장을 따른다.
- Loki와 서버(`demo`, `prod`)의 콘솔에는 예외의 종류와 위치만 남고 글은 남지 않는다. 글은 개발 PC의 콘솔에서 본다. 라이브러리가 로그의 **문장**에 직접 넣은 값은 걸러지지 않으니, 찾으면 `application.yml`의 `logging.level`에서 끈다.
- Loki가 꺼져 있으면 그동안의 로그는 버린다. 요청은 그대로 처리한다. 앱을 끄기 직전 1초쯤의 로그도 Loki에 없을 수 있다. 켜지지 않은 까닭은 `docker logs`에서 본다.

## 가짜 데이터

문제, 단어, 학습자 L1~L3의 기록을 넣는다. 내용은 docs의 [가상데이터](https://github.com/Team-Crewdy-READY/Crewdy-docs/blob/develop/docs/03-design/가상데이터.md)와 같다. 앱을 한 번 켜서 표를 만든 뒤에 실행한다.

```
docker compose up -d --wait
docker compose exec mysql sh -c "cd /seed && sh seed.sh"
```

- **실행하면 DB의 모든 기록을 지우고 처음 상태로 되돌린다.** 직접 넣은 기록과 등록한 문제도 지워진다. 초기화할 때도 같은 명령을 쓴다.
- `example.com`이 아닌 이메일의 계정이 있으면 아무것도 지우지 않고 `only_example_com_accounts` 오류로 멈춘다.
- 날짜는 가상데이터의 01-13(수)을 가장 최근 수요일로 옮긴다. 날짜에 기대는 테스트는 `Clock`을 고정한다.
- 비밀번호가 비어 있어 아직 L1~L3으로 로그인할 수 없다. Q101부터는 "가짜 문장 101"처럼 자동으로 채운 문제다.
- **가상데이터와 다른 점:** Q101부터도 공개 상태라 L1과 L3의 새 세트에 나올 수 있다. 그래서 L1의 첫 세트와 "새 문제가 4개뿐"인 시나리오는 문서대로 나오지 않는다. 맞추는 방법은 docs#180에서 정한다 ❓
- 배포 이미지에는 들어가지 않는다. **운영 DB에서 실행하지 않는다.**

## 새 API를 만들 때

- 권한은 `global/security/SecurityConfig`에 있다. docs의 API명세서 1-8 표와 `PermissionTest`에 함께 더한다. 더하지 않으면 로그인해도 403이다.
- 오류는 기능의 폴더에 `ErrorCode`를 구현한 enum을 두고, `BaseException`을 상속한 예외로 던진다.
- 로그인한 계정의 번호는 `@AuthenticationPrincipal Long accountId`로 받는다. 요청에 있는 번호는 쓰지 않는다.
- 로그인과 로그아웃은 `LoginSession`의 `start`와 `end`를 부른다. 역할은 요청마다 `CurrentRole`로 다시 본다. `account`가 구현하기 전에는 로그인이 이어지지 않는다.
- 세션은 MySQL의 `SPRING_SESSION`에 있어 서버를 다시 켜도 로그인이 이어진다. 계정의 모든 기기를 끊을 때는 `LoginSession.endAll`을 **바꾼 값이 커밋된 뒤에** 부른다. 부른 쪽의 트랜잭션과 따로 저장된다. 탈퇴할 때도 계정과 기록을 지운 것이 커밋된 직후에 부르고, 끊지 못해도 탈퇴는 성공이다 (D-118).
- 화면이 저절로 보내는 요청에는 `X-Background: true`가 있다. 이 요청은 로그인이 이어지는 시간을 늘리지 않는다 (docs의 API명세서 1-1).

## Postman

`postman/toeic-local.postman_environment.json`을 불러온다. 먼저 `GET {{baseUrl}}/api/me`를 부르고, 받은 `XSRF-TOKEN` 쿠키의 값을 `xsrfToken`에 넣는다. `GET`이 아닌 요청에는 `X-XSRF-TOKEN: {{xsrfToken}}` 헤더를 붙인다. 비밀번호와 쿠키는 환경 파일에 저장해 올리지 않는다.

## 배포

구조와 순서는 docs 레포의 시스템설계 4-1·4-2에 있다. **키와 비밀번호는 코드에 적지 않는다.** GitHub 환경의 Secrets와 AWS Secrets Manager에만 둔다.

처음 한 번 준비한다. **환경과 제한을 먼저 저장한 뒤에 이 워크플로를 `develop`에 머지한다.** 없는 환경으로 실행하면 승인 규칙이 없는 환경이 저절로 생긴다.

| 어디 | 무엇 |
| --- | --- |
| GitHub 환경 `demo`, `production` | `production`에는 승인자와 `main` 제한을, `demo`에는 `develop`과 `main` 제한을 건다. 둘 다 Secrets `AWS_ACCESS_KEY_ID`, `AWS_SECRET_ACCESS_KEY`, `SERVICE_NAME`. OIDC 권한을 받은 환경에는 `AWS_ROLE_ARN`을 넣는다. 있으면 액세스 키 대신 OIDC로 접속한다. `production`은 버튼을 누른 사람이 스스로 승인하지 못하게 한다(Prevent self-review). **관리자도 규칙을 건너뛰지 못하게 "Allow administrators to bypass configured protection rules"를 끈다.** 기본값은 켜짐이다 |
| 배포 키의 권한 | `demo`와 `production`의 키를 나눈다. **`demo`의 키로는 운영 서버에 명령을 보낼 수 없어야 한다.** `demo`는 승인 없이 돌기 때문이다. 나누지 못하면 운영 배포를 켜지 않는다. 비밀값은 서버의 IAM 역할이 읽으므로 배포 키에는 주지 않는다. 배포에는 `ecr:DescribeImages`, `ec2:DescribeInstances`, `ssm:SendCommand`, `ssm:GetCommandInvocation`이 필요하다. 이미지를 올리는 `demo`의 키에는 ECR에 올리는 권한도 준다 |
| GitHub 레포 변수 | `AWS_REGION`. 준비가 끝나면 `DEPLOY_ENABLED`를 `true`로 |
| ECR 저장소 | `<SERVICE_NAME>-backend`. 태그를 덮어쓰지 못하게(immutable) 만든다 |
| EC2 이름 | `<SERVICE_NAME>-demo-backend`, `<SERVICE_NAME>-production-backend`. 사용자 데이터에 `deploy/ec2-user-data.sh` |
| Secrets Manager | `<SERVICE_NAME>/demo/backend`, `<SERVICE_NAME>/production/backend`. 일반 텍스트로 한 줄에 `KEY=VALUE` 하나 |
| Parameter Store | 비밀이 아닌 설정. `/<SERVICE_NAME>/demo/backend/AI_MODEL`처럼 마지막에 환경 변수의 이름을 쓰고 종류는 String으로 한다. 바꾼 뒤 다시 배포해야 적용된다 |
| EC2의 IAM 역할 | ECR, Secrets Manager, Parameter Store(`ssm:GetParametersByPath`)를 읽는 권한과 SSM 연결. **시연과 운영의 역할을 따로 만들고, 각자 자기 환경의 Secrets Manager와 Parameter Store 경로만 읽게 한다.** 하나로 쓰면 승인 없이 도는 `demo` 배포가 운영 비밀값을 읽을 수 있다 |

**시연 서버의 MySQL**은 서버를 만든 뒤 **앱을 배포하기 전에** 한 번 켠다. 순서가 바뀌면 앱이 DB를 기다리다 2분이 지나 배포가 실패로 끝난다. 운영은 RDS를 쓰므로 실행하지 않는다.

1. Secrets Manager의 `<SERVICE_NAME>/demo/backend`에 세 줄을 넣는다. `SPRING_DATASOURCE_URL=jdbc:mysql://mysql:3306/toeic_demo`, `SPRING_DATASOURCE_USERNAME`(`root`는 안 된다), `SPRING_DATASOURCE_PASSWORD`(작은따옴표와 역슬래시는 안 된다). DB 이름이 `_demo`로 끝나지 않으면 멈춘다.
2. Session Manager로 시연 서버에 접속해 실행한다. `<커밋>`은 `develop`에 머지된 커밋 번호다.

   ```bash
   curl -fsSL https://raw.githubusercontent.com/Team-Crewdy-READY/Crewdy-backend/<커밋>/deploy/demo-mysql.sh -o /tmp/demo-mysql.sh
   sudo bash /tmp/demo-mysql.sh <SERVICE_NAME> <리전>
   ```

- 여러 번 실행해도 데이터를 지우지 않는다. 데이터는 볼륨 `toeic-mysql`에 있다. 서버를 다시 켜면 MySQL도 함께 켜진다.
- **비밀번호를 바꿀 때는 DB에서 먼저 바꾼다.** 비밀값만 바꾸면 이미 만든 DB에는 적용되지 않는다. 시연 서버에서 `sudo docker exec -it mysql mysql -u<계정> -p`로 들어가 `ALTER USER USER() IDENTIFIED BY '<새 비밀번호>';`를 실행하고, 비밀값을 바꾼 뒤 앱을 다시 배포한다.
- 메모리 같은 설정을 바꿀 때는 `sudo docker stop mysql && sudo docker rm mysql`로 컨테이너만 지우고 새 스크립트를 실행한다. 볼륨은 지우지 않는다.
- **처음 켜는 도중에 끊겨** 계속 로그인하지 못하면 DB가 덜 만들어진 것이다. 이때만 컨테이너를 지운 뒤 `sudo docker volume rm toeic-mysql`로 볼륨도 지우고 다시 실행한다. 볼륨을 지우면 데이터가 모두 없어진다.

- **수업용 공용 계정에는 가짜 데이터만 둔다.** 팀 밖의 사람도 자원을 볼 수 있다. 공용 Gmail의 비밀번호, AI 키, Slack 주소는 넣지 않는다 (docs의 아키텍처 9-6).
- **배포:** `develop`이나 `main`에 머지하면 이미지가 만들어진다. Actions > deploy > Run workflow에서 환경을 고른다. 운영은 브랜치를 `main`으로 고르고 승인을 받는다.
- **실패:** 새 버전이 2분 안에 켜지지 않으면 이전 버전으로 되돌리고 실패로 끝난다.
- **되돌리기:** 앞의 커밋 번호를 적어 다시 배포한다. DB는 되돌아가지 않는다.
- **스크립트 검사:** Linux에서 `bash deploy/test.sh`. CI에서도 돈다.

## 아직 없는 것

실제 메일 발송은 docs#180에서 만든다. **그 전에는 서버에서 가입하거나 비밀번호를 다시 정할 수 없다.**
