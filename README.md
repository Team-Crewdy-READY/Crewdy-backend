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

## 아직 없는 것

로그인과 보안, 오류 응답, `requestId`, API 문서, 첫 마이그레이션은 M1 이슈에서 만든다. **로그인이 들어오기 전에는 바깥에 배포하지 않는다.**
