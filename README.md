# architecture-template

Keycloak OAuth2/OIDC 로그인 + Redis 세션 + MyBatis/MariaDB + Spring Batch 일별 통계를 갖춘
**최소 기능 레퍼런스 아키텍처**. 목적은 기능 구현이 아니라 지정된 인프라/아키텍처 구성 자체를
검증하는 것이며, 구현된 비즈니스 기능은 "회원 로그인"과 "회원 일별 통계 배치" 두 가지뿐이다.
이 프로젝트의 모든 설계/프로세스 규칙은 `AGENTS.md`에 있다(로컬 전용 내부 문서라 GitHub에는
올라가지 않는다 — 이 저장소는 `*.md`를 GitHub에 올리지 않는 것이 기본 규칙이며, 이 README는
예외적으로 공개용으로 올린 것).

## 버전 히스토리

이 저장소는 버전 태그 대신 [`history/`](./history/) 폴더로 변경 이력을 남긴다
([`history/CHANGELOG.txt`](./history/CHANGELOG.txt) 참고). 현재 공개된 코드는 **v2**
(네이버클라우드 Terraform 인프라 + 로컬 docker-compose 개발환경 추가)이며, 그 이전 상태(회원
로그인/배치 핵심 슬라이스 + Jenkins CI/CD + nginx 무중단 배포)는 **v1**으로 기록되어 있다.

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
| 인프라 코드 (IaC) | Terraform (`NaverCloudPlatform/ncloud` provider) | [`infra/terraform/`](./infra/terraform/) |
| 로컬 개발 환경 | Docker Compose (MariaDB/Redis/Keycloak) | `docker-compose.yml` |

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

구현 위치: [`Jenkinsfile`](./Jenkinsfile), [`deploy/scripts/remote-deploy.sh`](./deploy/scripts/remote-deploy.sh),
[`deploy/systemd/architecture-template.service`](./deploy/systemd/architecture-template.service),
[`deploy/nginx/architecture-template.conf`](./deploy/nginx/architecture-template.conf).

```
Jenkins: Checkout → Test(mvn test) → Package(mvn package -DskipTests)
   → Deploy: WAS_HOSTS를 한 대씩 순서대로 처리
         for each WAS host:
            scp war + remote-deploy.sh → SSH 실행
               → 기존 war를 app.war.bak으로 백업
               → 새 war로 교체, systemd 서비스 재시작
               → /actuator/health 폴링으로 기동 확인
               → 실패 시 파이프라인 중단(백업에서 수동 복구 방법 출력)
   → nginx(deploy/nginx/architecture-template.conf)의 passive health check
     (max_fails/fail_timeout)가, 지금 재시작 중인 노드로의 연결 실패를 감지해
     자동으로 나머지 1대로만 트래픽을 보낸다 → 서비스 중단 없이 순차 배포 완료
```

- 한 번에 WAS 1대씩만 배포하는 것이 무중단의 전제 — 둘을 동시에 내리면 nginx가 보낼 곳이 없어진다.
- OSS nginx 기준이라 nginx-plus의 동적 업스트림 API는 쓰지 않고, 표준 **passive health check**로 처리한다.
- WAS 노드 사전 준비 사항은 `infra/terraform`의 `ncloud_init_script`(WAS용)로 자동화되어 있다 — 첫 부팅 시
  `/opt/architecture-template` 생성, [`deploy/systemd/architecture-template-sudoers`](./deploy/systemd/architecture-template-sudoers)를
  `/etc/sudoers.d/architecture-template`로 설치, systemd 유닛 등록까지 끝낸다(Terraform `file()`로
  `deploy/systemd/*` 원본을 그대로 읽어 심으므로 두 산출물 간 내용 drift 없음). `/opt/architecture-template/architecture-template.env`
  (DB/Redis/Keycloak 접속 정보, systemd `EnvironmentFile`)만은 비밀값이라 Terraform이 채우지 않으므로 여전히 수동 작성 필요.

### 4. 인프라 프로비저닝 (Terraform)

구현 위치: [`infra/terraform/`](./infra/terraform/) (자체 README에 사용법/검증방법 상세 — 로컬 전용 문서라 깃허브에는 올라가지 않음, `history/` 참고).

AGENTS.md 5절 다이어그램(VPC 1개, Web/WAS/DB 서브넷, 계층별 LB, 계층별 2대)을 그대로 코드화했다:
VPC → 서브넷(Web Public ×2 AZ, WAS/DB Private ×2 AZ, LB 전용 LOADB 서브넷, NAT Gateway 전용 NATGW 서브넷)
→ 계층별 Access Control Group(최소 허용 inbound) → 계층별 `ncloud_lb` → `ncloud_server`(Web/WAS ×2, DB ×1),
각 서버는 `ncloud_init_script`로 첫 부팅 시 필요한 소프트웨어/설정을 자동 구성한다(WAS는 위 배포 섹션의
사전 준비를, Web은 WAS 인스턴스의 실제 private IP를 채운 nginx 업스트림을, DB는 MariaDB와 앱 DB/유저를).
이 세션에서 `terraform apply`는 실행하지 않았다 — `fmt`/`validate`로만 검증, 실제 적용은 각자 계정에서 직접.

## 로컬 개발

사전 요구사항: Java 21, Maven, Docker(통합 테스트용 Testcontainers + 아래 docker-compose 둘 다).

```bash
# MariaDB + Redis + Keycloak(architecture-template realm/client 자동 import) 기동
cp .env.example .env   # 필요시 값 수정, .env는 gitignore됨
docker compose up -d

export JAVA_HOME=/opt/homebrew/opt/openjdk@21/libexec/openjdk.jdk/Contents/Home
export PATH="$JAVA_HOME/bin:$PATH"

# 전체 테스트 (단위 테스트 + MariaDB Testcontainers 통합 테스트 — docker-compose와 무관, 자체 컨테이너 사용)
mvn test

# WAR 빌드
mvn package

# 앱 실행 (docker-compose 스택이 떠 있는 상태에서)
mvn spring-boot:run
```

`docker-compose.yml`은 MariaDB(앱 DB/유저 자동 생성)·Redis·Keycloak(`deploy/keycloak/realm-export.json`을
`--import-realm`으로 가져와 `architecture-template` realm과 동일 이름의 confidential 클라이언트를
`SecurityConfig`가 쓰는 redirect-uri(`http://localhost:8081/login/oauth2/code/keycloak`)까지 맞춰서 생성,
로그인 테스트용 계정 `testuser`/`test1234` 포함)를 띄운다. 실제로 `docker compose up -d` 후 MariaDB/Redis
헬스체크 통과, Keycloak의 OIDC discovery 엔드포인트 응답, 임포트된 클라이언트의 redirect-uri를 관리자 API로
직접 확인했다.

주요 환경변수(`application.yml`·`.env.example` 참고): `DB_HOST`, `DB_PORT`, `DB_NAME`, `DB_USERNAME`, `DB_PASSWORD`,
`REDIS_HOST`, `REDIS_PORT`, `REDIS_PASSWORD`, `KEYCLOAK_CLIENT_ID`, `KEYCLOAK_CLIENT_SECRET`,
`KEYCLOAK_ISSUER_URI`, `SERVER_PORT`. 실제 운영/스테이징 시크릿은 코드/레포에 하드코딩하지 않는다 — `.env.example`에
들어있는 값(`DB_PASSWORD=app`, `KEYCLOAK_CLIENT_SECRET=local-dev-secret` 등)은 플레이스홀더가 아니라 **로컬
개발 전용으로 바로 동작하는 기본값**이며(`docker-compose.yml`/`deploy/keycloak/realm-export.json`과 짝을 이룸),
실제 배포 환경에서는 절대 재사용하면 안 된다. `.env`는 `.gitignore`로 제외되어 커밋되지 않는다.

## 범위에 대한 메모

- 구현된 기능은 회원 로그인 + 일별 통계 배치뿐이다(AGENTS.md §7). 그 외 기능은 의도적으로 없다.
- 배포 실패 시 자동 롤백은 아직 없다 — `remote-deploy.sh`가 실패하면 백업 war(`app.war.bak`)에서
  수동으로 복구하는 명령을 출력만 한다. 자동 롤백은 TODO.
- WAS 노드의 `/opt/architecture-template` 생성과 sudoers 설치는 `infra/terraform`의 `ncloud_init_script`로
  자동화했다(해당 모듈 README 참고). Jenkins가 Private WAS 서브넷에 실제로 SSH로 닿는 네트워크 경로
  (배스천/VPN/Jenkins를 VPC 내부에 둘지)는 AGENTS.md 다이어그램에 없는 정보라 여전히 TODO.
- DB는 단일 인스턴스(복제/클러스터링 범위 밖), `infra/terraform`의 DB 앞 LB는 그 한계 안에서만 유효.
- Spring Boot 버전은 AGENTS.md 결정에 따라 당분간 3.4.x를 유지하며, 4.0.x로의 마이그레이션은 TODO로 남겨둔다.
