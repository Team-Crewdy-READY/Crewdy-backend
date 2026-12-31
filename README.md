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
| `localhost:8080/swagger-ui.html` | API 명세 화면. 운영(`SPRING_PROFILES_ACTIVE=prod`)에서는 꺼진다 |
| `localhost:8081/actuator/health`, `/actuator/prometheus` | 상태와 메트릭. 바깥에 열지 않는다 |

올리기 전에 `./gradlew build`를 돌린다. 테스트는 실제 MySQL을 Docker로 켜서 한다.

## 새 API를 만들 때

- 권한은 `global/security/SecurityConfig`에 있다. docs의 API명세서 1-8 표와 `PermissionTest`에 함께 더한다. 더하지 않으면 로그인해도 403이다.
- 오류는 기능의 폴더에 `ErrorCode`를 구현한 enum을 두고, `BaseException`을 상속한 예외로 던진다.
- 로그인한 계정의 번호는 `@AuthenticationPrincipal Long accountId`로 받는다. 요청에 있는 번호는 쓰지 않는다.
- 로그인과 로그아웃은 `LoginSession`의 `start`와 `end`를 부른다. 역할은 요청마다 `CurrentRole`로 다시 본다. `account`가 구현하기 전에는 로그인이 이어지지 않는다.

## Postman

`postman/toeic-local.postman_environment.json`을 불러온다. 먼저 `GET {{baseUrl}}/api/me`를 부르고, 받은 `XSRF-TOKEN` 쿠키의 값을 `xsrfToken`에 넣는다. `GET`이 아닌 요청에는 `X-XSRF-TOKEN: {{xsrfToken}}` 헤더를 붙인다. 비밀번호와 쿠키는 환경 파일에 저장해 올리지 않는다.

## 아직 없는 것

로그인 API와 첫 마이그레이션은 M1 이슈에서 만든다. 세션은 아직 메모리에 있어 서버를 다시 켜면 로그인이 풀린다. **로그인이 들어오기 전에는 바깥에 배포하지 않는다.**
