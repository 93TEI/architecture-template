# architecture-template

Keycloak OAuth2/OIDC 로그인 + Redis 세션 + MyBatis/MariaDB + Spring Batch 일별 통계를 갖춘
**최소 기능 레퍼런스 아키텍처**. 목적은 기능 구현이 아니라 지정된 인프라/아키텍처 구성 자체를
검증하는 것이며, 구현된 비즈니스 기능은 "회원 로그인"과 "회원 일별 통계 배치" 두 가지뿐이다.
이 프로젝트의 모든 설계/프로세스 규칙은 [`AGENTS.md`](./AGENTS.md)에 있다.

## 기술 스택

| 영역 | 선택 | 비고 |
|---|---|---|
| 화면 | Thymeleaf | 서버사이드 렌더링 |
| 서버 프레임워크 | Spring Boot 3.4 | |
| 언어 | Java 21 | |
| 빌드 도구 | Maven | Gradle 미사용 |
| DB | MariaDB | |
| 영속성 | MyBatis | JPA/Hibernate 미사용 |
| DB 마이그레이션 | Flyway | `src/main/resources/db/migration` |
| 세션 저장소 | Redis (Spring Session Data Redis) | HttpSession을 Redis에 저장 |
| 인증/인가 | Keycloak (OAuth 2.0 + OpenID Connect) | SSO도 Keycloak 하나로 구성 |
| 배치 | Spring Batch | 회원 일별 신규가입 통계 |
| 패키징 | WAR (`spring-boot-maven-plugin`) | |
| 테스트 | JUnit 5, Mockito, AssertJ, Testcontainers(MariaDB) | |
| 배포 대상 | 네이버클라우드 (Jenkins → Maven → WAR → SSH) | |
| 무중단 배포 | nginx | |

## 아키텍처

### 인프라 구성 (네이버클라우드)

```
VPC
 └─ Web Subnet  (Public)    — nginx x2            ← Load Balancer
      └─ WAS Subnet (Private) — Spring Boot(+Batch) x2  ← Load Balancer
           └─ DB Subnet (Private) — MariaDB            ← Load Balancer
```

- Web subnet만 Public, WAS/DB subnet은 Private.
- 각 계층(Web/WAS/DB) 앞에 로드밸런서, 각 계층은 최소 2대 구성.
- 배포: Jenkins가 소스를 pull → Maven 빌드(jar → war 패키징) → SSH로 네이버클라우드 서버에 직접 배포 →
  nginx가 WAS 인스턴스를 순차 전환하며 무중단 배포.

### 애플리케이션 레이어링 (Clean Architecture)

```
presentation      (HomeController, Thymeleaf 템플릿)
      │  OidcUser / 요청·응답
      ▼
application       (MemberLoginService, MemberDailyStatisticsService)  ← 핵심 비즈니스 로직, 각 1곳
      │  도메인 포트(interface) 호출
      ▼
domain            (Member, MemberDailyStatistics, *Repository 포트)   ← 프레임워크 의존성 없음
      ▲  포트 구현
      │
infrastructure    (MyBatis Mapper/Adapter, SecurityConfig, RedisSessionConfig, Batch Job)
```

의존성은 항상 바깥(presentation/infrastructure) → 안쪽(domain)으로만 향한다. domain 패키지는
Spring, MyBatis 등 어떤 프레임워크 타입도 import하지 않는다.

## 동작 플로우

### 1. 로그인 (Keycloak OAuth2/OIDC + Redis 세션)

```
사용자 → [미인증] GET /
       → "Keycloak으로 로그인" 클릭 → /oauth2/authorization/keycloak
       → Keycloak 로그인 페이지 → 인증 성공 → Authorization Code 콜백
       → Spring Security가 Keycloak에서 Access/ID Token 교환
       → CustomOidcUserService.loadUser()
             → MemberLoginService.loginOrRegister(sub, email, name)
                   - 최초 로그인: Member 신규 저장 (JIT 프로비저닝)
                   - 기존 회원: 그대로 반환
       → 로그인 성공, HttpSession 발급
       → Spring Session Data Redis가 그 HttpSession을 Redis에 저장
             (Keycloak이 내려준 토큰은 OAuth2AuthorizedClient로 그 세션 안에 들어있으므로,
              결과적으로 Redis에 세션과 함께 저장된다 — 별도 토큰 저장소 없음)
       → GET / 재요청 시 "환영합니다, {name}님"
```

- `SecurityConfig`가 `AuthorizationRequestRepository`/`OAuth2AuthorizedClientRepository`를 세션 기반으로 명시 등록 — WAS가 2대로 수평 확장되어도 로그인 콜백을 다른 인스턴스가 받아 처리할 수 있다.
- `RedisSessionConfig`가 세션 직렬화를 Java 직렬화 대신 JSON(Jackson + Spring Security 보안 모듈)으로 바꿔, 토큰이 그대로 Java 직렬화되는 것을 피한다.
- 두 WAS가 동시에 같은 사용자의 "최초 로그인"을 처리해 `keycloak_sub` 유니크 제약이 충돌해도, `MemberLoginService`가 그 예외를 잡아 이미 저장된 회원을 재조회해 반환한다(경합에서 진 쪽도 에러 없이 정상 응답).

### 2. 일별 통계 배치 (Spring Batch)

```
배치 트리거(매일 1회) → memberDailyStatisticsJob
       → memberDailyStatisticsStep (Tasklet)
             → MemberDailyStatisticsService.aggregate(어제 날짜)
                   - 이미 그 날짜 통계가 있으면 재집계 없이 그대로 반환 (idempotent)
                   - 없으면 member 테이블에서 해당 날짜 신규가입자 수를 세어 저장
                   - 저장 중 유니크 제약 충돌(동시 실행) 시 저장된 값을 재조회해 반환
```

### 3. 배포 (Jenkins → Maven → WAR → nginx 무중단 배포)

```
Jenkins가 Git 소스 pull
   → mvn package (jar 산출물을 war로 패키징, spring-boot-maven-plugin)
   → SSH로 네이버클라우드 WAS 인스턴스에 직접 접속해 war 배포
   → nginx가 두 WAS 인스턴스 중 하나씩 순차적으로 내리고 올리며(rolling) 트래픽 전환
      → 서비스 중단 없이 새 버전으로 전환 완료
```

## 로컬 개발

사전 요구사항: Java 21, Maven, Docker(통합 테스트용 Testcontainers), 로컬 Keycloak/Redis/MariaDB
(또는 각각의 접속 정보를 아래 환경변수로 지정).

```bash
export JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home
export PATH="$JAVA_HOME/bin:$PATH"

# 전체 테스트 (단위 테스트 + MariaDB Testcontainers 통합 테스트)
mvn test

# WAR 빌드
mvn package
```

주요 환경변수(`application.yml` 참고): `DB_HOST`, `DB_PORT`, `DB_NAME`, `DB_USERNAME`, `DB_PASSWORD`,
`REDIS_HOST`, `REDIS_PORT`, `REDIS_PASSWORD`, `KEYCLOAK_CLIENT_ID`, `KEYCLOAK_CLIENT_SECRET`,
`KEYCLOAK_ISSUER_URI`, `SERVER_PORT`. 시크릿은 코드/레포에 하드코딩하지 않는다.

## 범위에 대한 메모

- 구현된 기능은 회원 로그인 + 일별 통계 배치뿐이다(AGENTS.md §7). 그 외 기능은 의도적으로 없다.
- Jenkinsfile, nginx 설정, 네이버클라우드 인프라 구성(Terraform 등)은 아직 작성되지 않았다 — 다음 단계.
- Spring Boot 버전은 AGENTS.md 결정에 따라 당분간 3.4.x를 유지하며, 4.0.x로의 마이그레이션은 TODO로 남겨둔다.
