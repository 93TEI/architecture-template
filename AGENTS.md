# architecture-template — 에이전트 작업 지침

이 문서는 이 저장소에서 코드를 작성/리뷰하는 모든 에이전트가 반드시 지켜야 하는 규칙이다.
목적은 완전한 서비스 구현이 아니라 **지정된 인프라/아키텍처 구성을 최소 기능으로 검증하는 템플릿**을 만드는 것이다. 기능은 "회원 로그인" 하나만 구현한다.

## 1. 기술 스택 (고정 — 임의 변경 금지)

| 영역 | 선택 | 비고 |
|---|---|---|
| 화면 | Thymeleaf | 서버사이드 렌더링 |
| 서버 프레임워크 | Spring Boot 3.4 | |
| 언어 | Java 21 | |
| 빌드 도구 | **Maven** | Gradle 사용 금지 (명시적 지시) |
| DB | MariaDB | |
| 영속성 | **MyBatis만 사용** | **JPA/Hibernate 사용 금지** (명시적 지시) |
| 세션 저장소 | Redis (Spring Session Data Redis) | 아래 2번 참고 |
| 인증/인가 | Keycloak (OAuth 2.0 + OpenID Connect) | |
| 배치 | Spring Batch | 회원 일별 통계 |
| 배포 | Jenkins → Maven → WAR → SSH → 네이버클라우드 | |
| 무중단 배포 | nginx | |

## 2. 인증 · 세션 구조 (정확한 동작 방식)

- Keycloak이 OAuth2 Authorization Code 플로우로 ID Token / Access Token / Refresh Token을 발급한다.
- Redis가 직접 저장하는 대상은 **HttpSession**이다 (Spring Session Data Redis).
- Keycloak이 발급한 토큰은 `OAuth2AuthorizedClient` 객체에 담기고, 기본 구현체인 `HttpSessionOAuth2AuthorizedClientRepository`를 통해 **바로 그 HttpSession 안에 저장**된다.
  → 즉 "세션을 Redis에 저장" = 그 세션에 담긴 토큰도 결과적으로 Redis에 저장됨. 별도의 토큰 전용 저장소를 만들지 않는다.
- WAS가 2대로 수평 확장되므로, `AuthorizationRequestRepository` / `OAuth2AuthorizedClientRepository`를 반드시 세션 기반(Spring Session 연동)으로 명시 설정해야 멀티 인스턴스에서 로그인 플로우가 깨지지 않는다.
  (근거: Spring Security GitHub Issue #7889 — OAuth2 Client 클러스터링 시 Spring Session + 세션 기반 Repository 구성 필수)
- Redis 세션 직렬화는 기본 Java 직렬화 대신 **JSON 직렬화**(`GenericJackson2JsonRedisSerializer` 등)로 설정한다. 토큰이 민감정보이므로 Java 직렬화 그대로 두지 않는다.
  (근거: 위 Spring Security 이슈에서 기본 Java 직렬화 시 OAuth2 client secret까지 직렬화되는 문제 지적)
- SSO는 Keycloak 하나로 구성 (별도 SSO 서버 없음).

## 3. 배치

- Spring Batch Job: 회원 일별 통계 집계. WAS subnet에서 동작(별도 배치 서버 분리하지 않음).

## 4. 배포 파이프라인

- Jenkins가 소스코드를 pull.
- Maven 빌드로 jar 생성 → war로 패키징(maven-war-plugin) → 배포 아티팩트는 war.
- Jenkins가 **SSH로 네이버클라우드 서버에 직접 접속**하여 배포 (별도 배포 오케스트레이터/에이전트 없이 SSH 직접 수행을 선호).
- nginx로 무중단 배포 구현 (예: 두 WAS 인스턴스 중 하나씩 순차 배포하며 nginx upstream 전환 — blue-green/rolling 방식).

## 5. 인프라 아키텍처 (네이버클라우드)

```
VPC
 └─ Web Subnet  (Public)   — nginx x2 ← LB
      └─ WAS Subnet (Private) — Spring Boot(+Spring Batch) x2 ← LB
           └─ DB Subnet (Private) — MariaDB ← LB
```

- Web subnet만 Public Subnet, WAS/DB subnet은 Private Subnet.
- 각 계층(Web/WAS/DB) 앞에 로드밸런서를 둔다.
- 각 계층은 최소 2대(2ea) 구성.

## 6. 작업 방식 (프로세스 규칙)

- **서브에이전트 2개 운용**: 구현 담당 1개 + 리뷰 담당 1개로 역할을 분리해서 운영한다.
- **TDD로 진행**: 테스트를 먼저 작성하고, 그 테스트를 통과시키는 구현을 작성한 뒤, 리팩토링한다.
- 단위 테스트는 "단위 테스트의 사고방식(Unit Testing: Principles, Practices, and Patterns)" 류의 원칙을 참고하여 작성한다: 하나의 테스트는 하나의 행위 단위를 검증, Given-When-Then 구조, 깨지기 쉬운 테스트(구현 세부사항에 결합된 테스트) 지양, 과도한 목(mock) 사용 지양, 회귀를 실제로 잡아낼 수 있는 테스트인지 검토.
- Clean Code / Clean Architecture를 최대한 지킨다: 레이어 분리(presentation / application / domain / infrastructure), 의존성 방향은 바깥에서 안쪽으로만, 핵심 로직(인증/인가 판단, 통계 집계 로직 등)은 중복 없이 한 곳에만 존재.
- **기능 구현 → 서브에이전트 리뷰 → 피드백 반영 재구현**을 기능 단위로 반복한다.
- **통과 기준: 리뷰 점수 90점 미만이면 통과시키지 않는다.** 리뷰는 아부/과대평가 없이 엄격하게 아래 기준으로만 채점한다:
  1. 위 1~5번에 명시된 요구사항(스택/인증-세션 구조/배포/인프라)을 실제로 지켰는가
  2. 코드/아키텍처가 확장성을 고려했는가, 그러면서 놓친 부분은 없는가
  3. 전반적인 코드 품질(클린 코드/클린 아키텍처 준수 여부)

## 7. 범위 제한

- 이 템플릿은 아키텍처 구성 검증이 목적이므로, 위에 명시되지 않은 기능(회원가입, 비밀번호 재설정, 마이페이지 등)은 구현하지 않는다.
- 회원 로그인(Keycloak OAuth2/OIDC 로그인 → 세션 발급) 외의 비즈니스 기능을 임의로 추가하지 않는다.
