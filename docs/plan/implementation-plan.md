기존 스켈레톤 충분히 파악했습니다. 이제 계획을 제시합니다.

---

# DevMatch 구현 계획 (Agent-Team, Ultra-Planned)

현재 상황 요약: Spring Boot 3.3.4 + Java 21 스켈레톤, JPA/Redis/ES/Batch/Querydsl/JJWT/S3/Actuator 의존성 구성됨. 엔티티는 User, TechStack, UserTechStack, Project, ProjectRole, Application, Team, TeamMember, ChatRoom, ChatMessage, `NotificationType` enum까지 작성됨. `ddl-auto: validate`이므로 **Flyway 도입이 필수**다. Git repo 아님 → worktree 불가 → **엄격한 파일 경로 소유권**으로 격리한다.

---

## 1. 아키텍처 검토

### 1.1 기존 스켈레톤 평가 (ratify / revise)

- **Ratify (유지)**: `BaseEntity`(Auditing), User/TechStack/UserTechStack/ProjectRole/Team/TeamMember/ChatRoom/ChatMessage 엔티티, enum 들, `DevMatchApplication` 부트 클래스, build.gradle 의존성 구성, `open-in-view: false`, `ddl-auto: validate`.
- **Revise (수정)**:
  - `Project.techStackIds`가 `Set<Long>` `@ElementCollection`로 돼있는데, P5 ES 색인할 때 조인 비용이 싸야 하고 match batch에서도 자주 쓰인다. → 그대로 두되 **`ProjectTechStack` 조인 엔티티를 추가하지 않음**(Jaccard용으로는 ID set만 있으면 충분하고, 이름 표시가 필요할 땐 `TechStackRepository.findAllByIdIn(...)`로 hydrate). 이 선택을 ratify한다.
  - `ChatRoom.participants`의 `@ManyToMany`는 편하지만 읽음 마커/마지막 읽은 메시지 같은 속성이 곧 필요해진다. → **`ChatRoomParticipant` 엔티티로 승격 (P6에서 수행)**. 기존 `@JoinTable`은 P6 에이전트가 제거한다.
  - `ChatMessage`에 `readBy` 없음 → 스펙상 Redis Set `{roomId}:{userId}:read`로 관리하므로 **엔티티에 컬럼 추가하지 않음**이 맞다. 스펙 유지.
  - `Application`이라는 클래스명이 Spring 관례 `@SpringBootApplication` 의미와 충돌하진 않지만 **IDE 자동완성 혼동이 심함** → **`ProjectApplication`으로 리네임** (P3에서 수행). 패키지 `domain.project` 유지.
  - `Notification` 엔티티 자체가 아직 없음 → P7에서 생성.
  - `MatchScore` 엔티티 없음 → P4에서 생성 (PostgreSQL 영속 + Redis 캐시).

### 1.2 패키지 레이아웃 확정

사용자 제안(`domain/infra/api` 3축)은 좋으나 **"모든 컨트롤러를 api 한 폴더에 모으면 도메인 경계가 깨진다"**. 아래처럼 **도메인 응집**을 우선하고 infra만 횡단 배치한다.

```
com.devmatch
├── DevMatchApplication.java
├── common/                    # 횡단 기반
│   ├── entity/BaseEntity.java
│   ├── error/                 # ApiError, ErrorCode, GlobalExceptionHandler
│   ├── web/                   # ApiResponse<T>, CursorPage, PageableResolver
│   ├── security/              # SecurityConfig, JwtAuthenticationFilter, CurrentUser, AuthPrincipal
│   ├── audit/                 # AuditorAwareImpl (선택)
│   ├── config/                # CorsConfig, OpenApiConfig, AsyncConfig, RedisConfig
│   └── metric/                # MetricNames, StructuredLogger
├── domain/
│   ├── user/       { entity, repository, service, controller, dto, query(Querydsl) }
│   ├── techstack/  # user에서 분리: TechStack 라이프사이클 자체가 독립적
│   ├── project/    { entity(Project, ProjectRole, ProjectApplication), ... }
│   ├── team/
│   ├── matching/   { MatchScore entity, JaccardMatcher, MatchingService, batch/ }
│   ├── search/     # ES 전용 도큐먼트 + 서비스 (domain인지 infra인지 논쟁거리지만, 비즈니스 로직 껴있음)
│   ├── chat/
│   ├── notification/   { Notification entity, channel/{WsChannel, MailChannel, PushChannel} }
│   ├── pm/         # P8 칸반, 마일스톤, 피어리뷰, webhook
│   └── publicapi/  # P9 공개 API 전용 컨트롤러 (인증 우회 경로)
└── infra/
    ├── github/     # GithubApiClient, GithubWebhookVerifier
    ├── oauth/      # CustomOAuth2UserService, OAuth2SuccessHandler
    ├── storage/    # S3PresignedUrlService
    ├── websocket/  # WebSocketConfig, StompChannelInterceptor, WsEventPublisher
    ├── mail/       # MailSender wrapper + Thymeleaf template loader
    ├── push/       # WebPushSender (VAPID)
    └── search/     # ElasticsearchConfig, IndexInitializer
```

**결정 근거**: 
- Controller를 도메인 폴더 안에 두는 게 "feature-per-package"의 장점(응집, 이동 쉬움). `api/` 단일 패키지는 거부한다.
- `techstack`을 `user`에서 분리한 이유: 기술스택 CRUD/autocomplete는 user 라이프사이클과 독립적이고 P5 ES와 강결합된다.
- `search`는 `domain/`에 둔다. 비즈니스 로직(highlight, weight boosting)이 있다.
- `pm`(project management)은 P8에서 신설. `project`와 분리한 이유는 파일 소유권 격리(P3 에이전트가 끝난 뒤 P8이 만지도록).

### 1.3 횡단 관심사 배치 결정

| 관심사 | 위치 | 소유 Phase |
|---|---|---|
| JWT 필터 | `common/security/JwtAuthenticationFilter.java` | P1 |
| SecurityConfig | `common/security/SecurityConfig.java` | P1 |
| Global Exception Handler | `common/error/GlobalExceptionHandler.java` | P0 (스켈레톤), P1이후 필요시 확장 |
| API 공통 응답 | `common/web/ApiResponse.java` | P0 |
| Auditing | 이미 있음 (`BaseEntity` + `@EnableJpaAuditing`) | P0에서 ratify |
| 메트릭 | `common/metric/MetricNames.java` + Micrometer 태그 표준 | P0 상수, P9 실제 계측 배선 |
| Structured logging | `common/metric/StructuredLogger.java` (key=value) | P0 유틸, P9 통합 |
| OpenAPI | springdoc-openapi starter 추가 + `common/config/OpenApiConfig.java` | P0에서 starter 추가, 각 도메인에서 어노테이션 |
| REST Docs | `src/test/java/.../docs/` + Asciidoctor task | P10 |
| CORS | `common/config/CorsConfig.java` | P1 |
| Redis config | `common/config/RedisConfig.java` (String/Object RedisTemplate 둘 다) | P0 |
| WS security | `infra/websocket/StompChannelInterceptor.java` | P6 (P1의 JwtService 소비) |

### 1.4 스펙 gap / 모순 정리

1. **`Application` 클래스명 혼동**: `ProjectApplication`으로 리네임 (P3).
2. **`Notification.readBy` vs 별도 테이블**: 스펙 문자열엔 `readBy`만 있는데 실제로는 `isRead` 단일 플래그. ERD 기준 **단일 boolean**으로 확정. 채팅 읽음 마커만 Redis Set 사용.
3. **Web Push 구독 영속화**: 스펙 누락 → `PushSubscription {id, userId, endpoint, p256dh, auth, userAgent, createdAt}` 엔티티 신설 (P7).
4. **GitHub Webhook secret**: 스펙에 비밀키 관리 불명 → `Project.webhookSecret`(컬럼 추가) 대신 **전역 `app.github.webhook-secret`** + **프로젝트당 `Project.githubRepo` + DB `ProjectWebhook{projectId, secret, installationId}`** 분리 (P8).
5. **JWT 갱신 경로**: 스펙에 refresh endpoint 없음 → `POST /api/auth/refresh` 추가, refresh 토큰은 Redis에 `refresh:{userId}:{jti}` 로 저장(rotation).
6. **Matching 후보 필터링**: Jaccard를 모든 `user × project` 쌍에 적용하면 O(N·M). 스펙 미명시 → **"tech_stack이 1개라도 겹치는 후보"로 프리필터링** 후 Jaccard. (P4 에서 구현; 위험 레지스터 참고.)
7. **MatchScore 저장 vs 캐시**: 스펙엔 "Redis 24h"만 있지만 배치 감사/디버깅에 DB가 필요. → **DB에 최신 스냅샷 저장 + Redis 핫패스 캐시**. (P4)
8. **Peer review → activity score 피드백**: 순환 의존. → 피드백 주기를 **다음 배치**로 분리(단방향, P4 배치가 P8 리뷰 점수를 읽는 쪽).
9. **Public API 인증**: `/api/public/**`만 `permitAll`. 나머지는 전부 JWT 필수. (P1 SecurityConfig 기본 deny-all.)

### 1.5 로컬 개발 인프라 (Docker Compose)

`docker-compose.yml`:

```yaml
services:
  postgres:   image: postgres:16        # 5432
  redis:     image: redis:7              # 6379
  elasticsearch: image: elasticsearch:8.14.3   # 9200 (single-node, security off)
  minio:    image: minio/minio           # 9000/9001, presigned URL 호환
  mailhog:  image: mailhog/mailhog       # 1025/8025
```

`application-local.yml` (gitignore 돼있으니 에이전트가 생성):
- minio 사용 시 `s3.endpoint-override: http://localhost:9000`, `path-style-access: true`
- mailhog 사용 시 `spring.mail.host: localhost, port: 1025, auth: false, starttls: false`

---

## 2. 페이즈 분해 & 의존성 그래프

```
P0 ── P1 ─┬─ P2 ──┬─ P3 ── P4 ── P9
          │       │              │
          │       └── P5 ────────┤
          │                      │
          └─────── P6 ───────────┤
                    │            │
                    └── P7 ──────┤
                                 │
                                 └── P8 ── P10
```

- **동시 실행 가능**: P5/P6 (P1·P2 후), P4 단독, P7 (P3·P6 후), P8 (P3 후 독립).
- 각 페이즈 정의는 섹션 2.1~2.11.

### 2.1 P0 Foundation

- **Goal**: 빌드/공통 인프라 확정, Flyway 도입, 공통 유틸 제공.
- **Owned paths**:
  - `build.gradle`, `docker-compose.yml`, `application-local.yml`
  - `src/main/resources/db/migration/V1__init.sql` (전체 초기 스키마; 기존 엔티티 전부 반영)
  - `src/main/java/com/devmatch/common/**` (단 `security/**`는 P1 소유)
  - `src/main/java/com/devmatch/common/error/**`
  - `src/main/java/com/devmatch/common/web/**`
  - `src/main/java/com/devmatch/common/config/RedisConfig.java`
  - `src/main/java/com/devmatch/common/metric/**` (상수만, 계측 로직은 P9)
- **Prereqs**: 없음.
- **Deliverables**:
  - Flyway 의존성 추가, V1 마이그레이션 (`users`, `tech_stacks`, `user_tech_stacks`, `user_preferred_roles`, `projects`, `project_roles`, `project_tech_stacks`, `applications`, `teams`, `team_members`, `chat_rooms`, `chat_room_participants`, `chat_messages` — 기존 엔티티와 컬럼/인덱스 전부 매칭).
  - `ApiResponse<T>`, `CursorPage<T>`, `ErrorCode`, `ApiException`, `GlobalExceptionHandler`, `MetricNames` 상수.
  - Docker Compose 5종. `application-local.yml` 예시.
  - springdoc-openapi-starter-webmvc-ui 의존성 + `OpenApiConfig`.
- **Tests**: `@SpringBootTest`로 ApplicationContext 기동 검증 (Testcontainers + Flyway migrate 성공).
- **DoD**: `./gradlew bootRun --args='--spring.profiles.active=local'`이 Docker Compose 띄운 상태에서 포트 바인딩까지 성공. `./gradlew test`가 context-load 테스트 통과.

### 2.2 P1 Auth

- **Goal**: GitHub OAuth2 로그인 → JWT 발급 + 검증 + refresh rotation + SecurityConfig.
- **Owned paths**:
  - `src/main/java/com/devmatch/common/security/**` (SecurityConfig, JwtAuthenticationFilter, JwtService, CurrentUser, AuthPrincipal, JwtProperties)
  - `src/main/java/com/devmatch/common/config/CorsConfig.java`
  - `src/main/java/com/devmatch/infra/oauth/**` (CustomOAuth2UserService, OAuth2SuccessHandler, OAuth2FailureHandler)
  - `src/main/java/com/devmatch/domain/user/AuthController.java`, `AuthService.java`, `AuthRefreshRequest.java`, `TokenResponse.java`
  - Flyway `V2__auth.sql` (필요시 user 컬럼 추가, 여기선 없음. refresh token은 Redis만 씀).
- **Prereqs**: P0.
- **Deliverables**: `/api/auth/refresh`, `/api/auth/logout`, OAuth2 redirect handler가 프론트로 `?access_token=&refresh_token=`로 리다이렉트 (or httpOnly cookie — 결정: **쿠키 + Authorization 헤더 둘 다 수용**. 웹 프론트는 쿠키, 모바일은 헤더).
- **Tests**: `JwtServiceTest` (단위), `SecurityConfigIntegrationTest` (MockMvc + Testcontainers Redis).
- **DoD**: 토큰으로 보호된 더미 엔드포인트에 접근 가능. 만료 토큰 401. refresh rotation 동작.

### 2.3 P2 TechStack + User Profile enrichment

- **Goal**: TechStack CRUD/autocomplete 기반, User 프로필 + GitHub API 기반 자동 태깅.
- **Owned paths**:
  - `src/main/java/com/devmatch/domain/techstack/**` (TechStackRepository, TechStackService, TechStackController, TechStackDto, TechStackImporter bootstrap)
  - `src/main/java/com/devmatch/domain/user/UserRepository.java`, `UserService.java`, `UserController.java`, `UserTechStackRepository.java`, `UserQueryRepository.java`, `UserDto들`, `UserProfileEnricher.java`
  - `src/main/java/com/devmatch/infra/github/**` (GithubApiClient, GithubRepoSummary, GithubActivityService — `getActivity(githubUsername) → ActivitySnapshot{commits6m, repoCount, stars}`)
  - Flyway `V3__techstack_seed.sql` (Java, Spring, React, …) 
- **Prereqs**: P1.
- **Consumes from P1**: `AuthPrincipal`, `JwtService` (테스트용).
- **Exposes to later phases**:
  - `UserTechStackRepository.findAllByUser(User)` → P4 Matching, P5 Search
  - `GithubActivityService.getActivitySnapshot(githubUsername)` → P4
  - `TechStackRepository.findAllByIdIn(Set<Long>)` → P4, P5
- **Tests**: `UserProfileEnricherTest` (WireMock GitHub), `TechStackControllerTest` (REST Docs 대상 포함).
- **DoD**: `PUT /api/me/profile`로 프로필 수정, `POST /api/me/sync-github`으로 언어/활동 당겨와서 UserTechStack 자동 upsert.

### 2.4 P3 Projects + Applications + Teams

- **Goal**: 프로젝트 등록/조회/상태 전이, 지원/수락/거절 플로우, 팀 생성.
- **Owned paths**:
  - `src/main/java/com/devmatch/domain/project/**` (Project, ProjectRole, **ProjectApplication** (rename), Repositories, Service, Controller, Querydsl, Dto)
  - `src/main/java/com/devmatch/domain/team/**` (TeamRepository, TeamService — ChatRoom 자동 생성은 P6 인터페이스 `ChatRoomProvisioner` 호출)
  - Flyway `V4__application_rename.sql` (만약 V1에서 이미 `applications`로 생성했다면 no-op; 클래스만 리네임).
- **Prereqs**: P1, P2.
- **Consumes**: `UserRepository`, `AuthPrincipal`.
- **Exposes**:
  - `ProjectRepository.findAllByStatus(ProjectStatus)` → P4, P5, P9
  - `ProjectEventPublisher` (Spring `ApplicationEventPublisher` 래퍼) → P7 notification (APPLICATION_RECEIVED 등)
  - `ChatRoomProvisioner` **인터페이스** in `domain/team/ChatRoomProvisioner.java` → P6 구현
  - `MatchingTrigger` 인터페이스 → P4 구현 (프로젝트 생성시 즉시 재계산 트리거)
- **Tests**: `ProjectServiceTest` (상태 전이), `ApplicationFlowIntegrationTest` (Testcontainers).
- **DoD**: CRUD + apply/accept/reject + 수락 시 Team + 이벤트 발행.

### 2.5 P4 Matching

- **Goal**: Jaccard 기반 MatchScore 계산 서비스, 일일 배치, Redis 캐시.
- **Owned paths**:
  - `src/main/java/com/devmatch/domain/matching/**` (MatchScore entity, MatchScoreRepository, JaccardMatcher, MatchingService, MatchingController (`/api/me/recommendations`), batch/MatchingJobConfig, batch/MatchingTasklet)
  - Flyway `V5__match_score.sql`
- **Prereqs**: P2, P3.
- **Consumes**: `UserTechStackRepository`, `ProjectRepository`, `GithubActivityService`, `MatchingTrigger` 인터페이스 구현.
- **Exposes**: `MatchingService.top(userId, limit)` → P9 public stats, P7 weekly recommendation.
- **Prefilter 전략**: PostgreSQL `exists (select 1 from project_tech_stacks pts where pts.project_id = p.id and pts.tech_stack_id in :userTechIds)` → Jaccard는 후보만.
- **Tests**: `JaccardMatcherTest` (단위), `MatchingJobIntegrationTest` (Spring Batch Test + Testcontainers).
- **DoD**: 배치 1회 실행시 모든 RECRUITING 프로젝트×활성 사용자 prefilter → 상위 N 개 MatchScore DB + Redis `match:user:{userId}` TTL 24h.

### 2.6 P5 Search (Elasticsearch)

- **Goal**: 프로젝트 인덱싱, 자동완성, 하이라이트.
- **Owned paths**:
  - `src/main/java/com/devmatch/domain/search/**` (ProjectDocument, ProjectSearchRepository (ES), ProjectSearchService, ProjectSearchController, TechStackAutocompleteService)
  - `src/main/java/com/devmatch/infra/search/**` (ElasticsearchConfig, IndexInitializer, AnalyzerSettings — edge_ngram 한글/영문)
- **Prereqs**: P2, P3. (P3과 병렬 불가능: Project 엔티티 확정 필요.)
- **Consumes**: `ProjectRepository`, `TechStackRepository`.
- **Hooks**: `@TransactionalEventListener(ProjectCreatedEvent)` → 인덱싱. 초기 벌크 리인덱스 커맨드 (`POST /internal/search/reindex` ADMIN only).
- **Tests**: Testcontainers Elasticsearch, `ProjectSearchServiceTest`.
- **DoD**: `/api/projects/search?q=리액트` 하이라이트된 결과. `/api/tech-stacks/autocomplete?prefix=ja`.

### 2.7 P6 Chat

- **Goal**: STOMP 실시간 채팅, Redis 읽음 마커, S3 presigned 업로드.
- **Owned paths**:
  - `src/main/java/com/devmatch/domain/chat/**` (ChatRoom/ChatMessage 리파지토리, ChatService, ChatController, ChatWebSocketController (`@MessageMapping("/chat/{roomId}/send")`), ChatReadTracker (Redis), ChatRoomParticipant entity — @ManyToMany 치환)
  - `src/main/java/com/devmatch/domain/team/ChatRoomProvisionerImpl.java` (P3의 인터페이스 구현 — **P3 소유 디렉토리 안의 인터페이스만 읽기**, 구현체는 chat 폴더 또는 team 폴더의 지정된 파일 하나).
  - `src/main/java/com/devmatch/infra/websocket/**` (WebSocketConfig, StompChannelInterceptor, WsEventPublisher)
  - `src/main/java/com/devmatch/infra/storage/**` (S3PresignedUrlService, S3Config)
  - Flyway `V6__chat_participant.sql` (chat_room_participants를 별도 엔티티로 승격).
- **Prereqs**: P1, P3.
- **Consumes**: `JwtService` (STOMP CONNECT 헤더 인증), `UserRepository`.
- **Exposes**: `WsEventPublisher.sendToUser(userId, topic, payload)` → P7 알림 채널.
- **Tests**: `ChatServiceTest`, `StompIntegrationTest` (TestRestTemplate + WebSocketStompClient).
- **DoD**: WS 연결 + 메시지 송수신 + 읽음 표시 + S3 presigned 응답.

### 2.8 P7 Notifications

- **Goal**: 다중 채널 알림 (WS + Mail + Web Push).
- **Owned paths**:
  - `src/main/java/com/devmatch/domain/notification/**` (Notification entity, PushSubscription entity, Repositories, NotificationService, NotificationController, channel/WsChannel, channel/MailChannel, channel/PushChannel, template/NotificationTemplates)
  - `src/main/java/com/devmatch/infra/mail/**` (MailSenderAdapter + Thymeleaf loader)
  - `src/main/java/com/devmatch/infra/push/**` (WebPushSender — `nl.martijndwars:web-push` 사용, VAPID 키)
  - `src/main/resources/templates/mail/**`
  - Flyway `V7__notifications.sql` (`notifications`, `push_subscriptions`)
- **Prereqs**: P3 (events), P6 (WsEventPublisher).
- **Consumes**: `ApplicationEventPublisher` 이벤트들 (P3에서 발행), `WsEventPublisher` (P6), `MatchingService.top` (P4 weekly).
- **Exposes**: `NotificationService.send(userId, NotificationType, payload)`.
- **Tests**: 이벤트 → 3채널 fan-out 단위 테스트 (Mockito), MailHog 통합 테스트.
- **DoD**: 지원 접수 시 호스트 알림 3채널 fan-out (실패 채널이 있어도 다른 채널 계속). 주간 배치 weekly_recommendation.

### 2.9 P8 Project Management

- **Goal**: 칸반, 마일스톤, GitHub 리포 webhook → 커밋 자동 로그, 완료 후 피어 리뷰.
- **Owned paths**:
  - `src/main/java/com/devmatch/domain/pm/**` (KanbanColumn, KanbanCard, Milestone, CommitLog, PeerReview 엔티티 + 서비스 + 컨트롤러)
  - `src/main/java/com/devmatch/infra/github/GithubWebhookVerifier.java`, `GithubWebhookController.java` 는 pm 폴더 아래.
  - Flyway `V8__pm.sql`.
- **Prereqs**: P3.
- **Consumes**: `ProjectRepository`, `TeamMemberRepository`.
- **Exposes to P4**: `PeerReviewRepository.averageScoreByUser(userId)` → Matching activity 가중치에 합산 (P4가 이 리파지토리를 **선택적**으로 소비 — bean 있으면 사용, 없으면 0.0).
- **Tests**: webhook HMAC 검증 테스트, 칸반 상태 전이 테스트.
- **DoD**: GitHub push webhook이 `CommitLog`를 쌓고, 완료 프로젝트의 팀원이 서로 리뷰 가능.

### 2.10 P9 Public API + Observability

- **Goal**: 공개 API 3종 + 메트릭 계측 + 구조화 로그 + Sentry.
- **Owned paths**:
  - `src/main/java/com/devmatch/domain/publicapi/**` (PublicProjectController, PublicTechStackController, PublicStatsController)
  - `src/main/java/com/devmatch/common/metric/**` 계측 배선 (Micrometer `Timer`, `Counter` — `MetricNames` 상수만 P0가 만들어두고 여기서 binding)
  - `src/main/java/com/devmatch/common/observability/**` (StructuredLogFilter, SentryConfig, MDC user/featureTag enricher)
  - `build.gradle`에 Sentry starter, structlog 대안 (`net.logstash.logback:logstash-logback-encoder`) 추가.
  - `src/main/resources/logback-spring.xml`
- **Prereqs**: P3, P4, P5, P6 (측정 대상이 존재해야 함).
- **Tests**: Public API 통합 테스트 + REST Docs. Metric 엔드포인트 `/actuator/prometheus`에 커스텀 이름 노출 검증.
- **DoD**: `matching_score_calculation_duration_seconds`, `application_accept_rate` 등 전부 /prometheus에서 scrape 가능. `project_searched` 구조화 로그 출력.

### 2.11 P10 CI/CD + REST Docs output

- **Goal**: GitHub Actions 파이프라인, REST Docs HTML, Docker 이미지 빌드, 배포 템플릿.
- **Owned paths**:
  - `.github/workflows/ci.yml`, `.github/workflows/cd.yml`
  - `Dockerfile`, `.dockerignore`
  - `build.gradle`에 Asciidoctor plugin + task 와이어링 (`bootJar`가 `src/main/resources/static/docs`에 복사).
  - `src/docs/asciidoc/index.adoc`
  - `scripts/*.sh`
- **Prereqs**: 모든 이전 페이즈 (적어도 P9까지 테스트가 REST Docs snippet 생성한 상태).
- **Tests**: CI에서 `./gradlew check asciidoctor` 성공.
- **DoD**: push → CI 통과, main 머지 → 이미지 push + EC2 배포 스크립트 실행.

---

## 3. Phase 간 인터페이스 컨트랙트

모든 인터페이스는 **소스코드로 선언되는 Spring Bean 시그니처**다. 상위 Phase가 하위에게 넘기는 "API surface"만 명시.

### P0 → 모두
- `com.devmatch.common.entity.BaseEntity`
- `com.devmatch.common.web.ApiResponse<T>`, `ApiResponse.ok(data)`, `ApiResponse.error(ErrorCode)`
- `com.devmatch.common.web.CursorPage<T>`
- `com.devmatch.common.error.ErrorCode` (enum + message + httpStatus), `ApiException(ErrorCode, Object... args)`
- `com.devmatch.common.metric.MetricNames` 상수: `MATCHING_DURATION`, `SEARCH_DURATION`, `CHAT_DELIVERED`, `APPLICATION_TOTAL`, `APPLICATION_ACCEPT_RATE`, `NOTIFICATION_SENT`.
- Redis `StringRedisTemplate` + `RedisTemplate<String,Object>` 빈.

### P1 → 모두
```java
package com.devmatch.common.security;
public interface JwtService {
  String issueAccessToken(Long userId, Set<String> roles);
  String issueRefreshToken(Long userId);
  Optional<AuthPrincipal> parse(String token);
}
public record AuthPrincipal(Long userId, Set<String> roles) {}
// 컨트롤러에서 @AuthenticationPrincipal AuthPrincipal me
```
- `@CurrentUser` 메타 어노테이션(선택).
- SecurityFilterChain 빈: `/api/auth/**`, `/api/public/**`, `/actuator/health`, `/v3/api-docs/**`, `/swagger-ui/**`은 permitAll. 그 외 authenticated.

### P2 → P3, P4, P5, P7
```java
package com.devmatch.domain.user;
public interface UserRepository extends JpaRepository<User, Long> {
  Optional<User> findByGithubId(String githubId);
  Optional<User> findByEmail(String email);
}
public interface UserTechStackRepository extends JpaRepository<UserTechStack, Long> {
  List<UserTechStack> findAllByUser(User user);
  List<UserTechStack> findAllByUserId(Long userId);
}
package com.devmatch.domain.techstack;
public interface TechStackRepository extends JpaRepository<TechStack, Long> {
  List<TechStack> findAllByIdIn(Collection<Long> ids);
  Optional<TechStack> findByName(String name);
}
package com.devmatch.infra.github;
public interface GithubActivityService {
  ActivitySnapshot snapshot(String githubUsername);
}
public record ActivitySnapshot(int commitsLast6Months, int repoCount, int totalStars, Map<String,Integer> languagesBytes) {}
```

### P3 → P4, P5, P6, P7, P8, P9
```java
package com.devmatch.domain.project;
public interface ProjectRepository extends JpaRepository<Project, Long> {
  List<Project> findAllByStatus(ProjectStatus status);
  Page<Project> findAllByStatus(ProjectStatus s, Pageable p);
}
public interface ProjectApplicationRepository extends JpaRepository<ProjectApplication, Long> { ... }

package com.devmatch.domain.team;
public interface ChatRoomProvisioner {   // P6 구현
  Long provisionTeamRoom(Team team);
}

// ApplicationEventPublisher 이벤트 (P7이 listen)
public record ApplicationSubmittedEvent(Long applicationId, Long projectId, Long applicantId, Long hostId) {}
public record ApplicationAcceptedEvent(Long applicationId, Long teamId) {}
public record ApplicationRejectedEvent(Long applicationId) {}
public record ProjectRecruitingClosedEvent(Long projectId) {}
public record ProjectCreatedEvent(Long projectId) {}  // P5 리스너

// MatchingTrigger (P4 구현)
public interface MatchingTrigger { void recomputeForProject(Long projectId); }
```

### P4 → P7, P9
```java
package com.devmatch.domain.matching;
public interface MatchingService {
  List<MatchResult> top(Long userId, int limit);  // Redis 먼저, miss 시 DB.
}
public record MatchResult(Long projectId, double score, List<String> reasons, Instant calculatedAt) {}
```

### P6 → P7
```java
package com.devmatch.infra.websocket;
public interface WsEventPublisher {
  void sendToUser(Long userId, String destinationSuffix, Object payload); // /queue/{suffix}
  void sendToTopic(String topic, Object payload);
}
```

### P7 → 모두 (optional 소비자)
```java
package com.devmatch.domain.notification;
public interface NotificationService {
  void send(Long userId, NotificationType type, Map<String,Object> payload);
}
```

### P8 → P4
```java
package com.devmatch.domain.pm;
public interface PeerReviewStats {   // P4는 @Autowired(required=false)
  double averageScoreForUser(Long userId);
}
```

---

## 4. 리스크 레지스터

| # | 리스크 | 확률 × 영향 | 완화책 |
|---|---|---|---|
| R1 | **에이전트 간 파일 충돌** (git 아님 → 되돌리기 어려움) | H × H | (a) 페이즈별 **파일 경로 globs**를 프롬프트에 명시 + "do not touch" 리스트. (b) **P0 시작 직전에 `git init`**을 사람이 수행 후 각 페이즈 완료마다 커밋. (c) 동시 실행 페이즈는 **디렉토리 단위로 완전 disjoint**인 것만 (P5·P6, P7·P8 등). `build.gradle`은 한 번에 한 에이전트만. |
| R2 | **마이그레이션 드리프트** (`ddl-auto: validate`) | H × M | Flyway 채택(P0). 각 페이즈는 **`V{N}__*.sql` 신규 파일만 추가**, 이전 파일 수정 금지. Testcontainers에서 전체 migrate+validate 통과가 DoD. |
| R3 | **시크릿 누수** (JWT/OAuth/VAPID/S3) | M × H | `.gitignore`에 이미 `application-secret.yml` 포함. 모든 시크릿은 `${ENV:default}` 패턴만. 로컬은 `application-local.yml`(gitignored) + `.env.example` 템플릿 제공. CI는 GitHub Actions secrets. |
| R4 | **Jaccard O(N·M)** (사용자 10k × 프로젝트 1k = 1천만 쌍) | M × H | P4에서 **SQL prefilter** (`project_tech_stacks` 교집합 ≥1) → 후보만 Jaccard. 또한 사용자 측도 "마지막 로그인 30일 이내"로 필터. 배치 스텝 chunk=500, 커밋마다 Redis pipeline. |
| R5 | **ES/Postgres 이중 쓰기 정합성** (프로젝트 생성 → ES 인덱싱 실패) | M × M | `@TransactionalEventListener(phase=AFTER_COMMIT)`로 인덱싱. 실패 시 재시도 큐(Redis LIST `search:reindex:retry`), 배치 클린업. 완전 복구는 `POST /internal/search/reindex`. |
| R6 | **STOMP 인증** (WS는 HTTP 필터 안 탐) | M × M | `StompChannelInterceptor`에서 CONNECT 프레임의 `Authorization` 헤더 읽어 `JwtService.parse()`. 인증 실패 시 ERROR 프레임. 상세 설계는 P6 프롬프트에 포함. |
| R7 | **GitHub API rate limit** (5k/h authed, 60/h unauth) | L × M | `infra/github/GithubApiClient`에 **GitHub App 토큰 + per-user OAuth token** 둘 중 하나 선택 가능. WireMock 기반 테스트. 429 시 exponential backoff, Redis 카운터 `github:rate:{hour}`. |
| R8 | **Windows 개발환경** (Docker Desktop 필요, path separator 이슈) | L × L | Gradle은 OS-agnostic. 모든 파일 쓰기는 forward slash. 에이전트 프롬프트에 **"항상 절대 경로 + forward slash"** 명시. |

---

## 5. Agent 실행 플랜

### 5.1 공통 규칙 (모든 페이즈 공통, 프롬프트 상단에 포함)

- **격리**: 자신의 `Owned paths`만 쓰기. 다른 페이즈 파일은 **읽기만**. 의심스러우면 작성 전에 glob으로 충돌 검사.
- **git**: 이 리포는 계획 수행 시작 시 사람이 `git init`한다(사전 조건). 각 에이전트는 완료 후 `git status`만 찍어 보고 (커밋은 사람/조정자가 수행).
- **코딩 컨벤션**:
  - Java 21, Lombok `@Getter`/`@RequiredArgsConstructor`/`@Slf4j` 선호, `@Data` 금지, 엔티티는 `@NoArgsConstructor(access = PROTECTED)` + 정적 팩토리.
  - 패키지 가시성: 컨트롤러/서비스는 `public`, 리파지토리 구현/헬퍼/Dto는 package-private 우선.
  - Querydsl Q-class: `build/generated/querydsl` (이미 설정됨).
  - DTO는 `record` 기본, 변환은 `Mapper` 정적 메서드.
  - 모든 `@RestController`는 `/api/...` 프리픽스. 공개 API는 `/api/public/...`.
  - 예외: 도메인 로직은 `throw new ApiException(ErrorCode.X)` 만 사용.
  - 트랜잭션: 서비스 레이어에서 `@Transactional(readOnly=true)` 기본, 쓰기 메서드만 `@Transactional`.
- **테스트**:
  - 단위 테스트 Mockito.
  - 통합 테스트는 `@SpringBootTest + @Testcontainers` (Postgres는 공유 static, ES는 @DynamicPropertySource).
  - 컨트롤러 테스트 `@WebMvcTest` + `@WithMockUser`.
  - REST Docs 대상 엔드포인트는 P10에서 `.adoc` 조립, 각 페이즈는 `document("xxx", ...)` 호출만 책임.
- **마이그레이션**: 신규 `V{N}__*.sql` 만 추가, 기존 파일 수정 금지. N은 `db/migration` 디렉토리에서 최댓값+1.
- **금지**: `ddl-auto` 변경, 다른 페이즈 엔티티 수정, `build.gradle` 의존성은 **본인 페이즈에 꼭 필요한 것만 추가**, 전체 리포맷 금지.

### 5.2 Subagent 타입 & 병렬성

| 페이즈 | 서브에이전트 타입 | 병렬 가능 페어 |
|---|---|---|
| P0 | general-purpose | 단독 |
| P1 | general-purpose | 단독 (모두가 대기) |
| P2 | general-purpose (GitHub 통합 때문에 Explore 선행 권장) | 단독 |
| P3 | general-purpose | 단독 |
| P4 | general-purpose | **P5와 병렬 가능** (disjoint) |
| P5 | general-purpose | **P4와 병렬 가능** |
| P6 | general-purpose | P4/P5 완료 후 **P7·P8과 병렬 가능** |
| P7 | general-purpose | **P8과 병렬 가능** |
| P8 | general-purpose | **P7과 병렬 가능** |
| P9 | general-purpose | 단독 (`common/`, `build.gradle` 동시 수정) |
| P10 | general-purpose | 단독 |

- **탐색형 선행(Explore subagent)**: P2 GitHub API shape 확인, P5 ES 매핑 확인용으로 각 페이즈 시작 전에 짧게 실행.
- **동시 실행 전 체크리스트**: `build.gradle`에 의존성을 동시에 추가하는 에이전트가 없는지 확인. 있다면 순차화.

### 5.3 충돌 방지 메커니즘 (git worktree 대체)

1. **사전**: 사람이 `git init` + 초기 커밋. 각 페이즈 전 새 브랜치(`phase/P3-projects`)를 만들고 페이즈 완료 후 머지. 에이전트에게는 브랜치 지정만 전달.
2. **파일 경로 원자 소유권**: 섹션 2의 `Owned paths` 가 계약. 병렬 에이전트의 소유 경로는 **공통 조상(prefix) 없음**을 코디네이터가 검증.
3. **공유 파일(build.gradle / application.yml / logback-spring.xml)**: 페이즈당 한 번만 터치. 병렬 페이즈는 **둘 다 공유 파일이 필요하면 순차화**하거나, 프로파일별 파일(`application-search.yml` 등)로 분리하도록 지시.
4. **마이그레이션 넘버링 레이스**: 병렬 실행 전에 사람이 각 페이즈에 `V5, V6` 슬롯을 예약 배정 (프롬프트에 명시).

---

## 6. 페이즈별 단독 실행 프롬프트 템플릿

> 사용법: 각 템플릿을 그대로 복사해서 `Agent()` 워커에 붙여넣는다. `{{...}}`는 현 시점의 경로나 슬롯으로 치환.

---

### 6.0 P0 프롬프트

```
역할: Spring Boot 3 Foundation Engineer.

목표: DevMatch 리포의 공통 기반(빌드, Flyway, 공통 유틸, Docker Compose)을 확정한다.

워킹 디렉토리: C:/Users/User/Documents/jaejinu_project/jaejinu_project003_matching_platform

소유 경로 (너만 이 경로에 파일을 쓴다):
- build.gradle                                       (Flyway 의존성 + springdoc 추가만)
- docker-compose.yml                                  (신규)
- .env.example                                        (신규)
- src/main/resources/application.yml                  (기존 - 최소 수정; Flyway 활성화 블록만)
- src/main/resources/application-local.yml            (신규; MinIO, Mailhog 오버라이드)
- src/main/resources/db/migration/V1__init.sql       (신규; 아래 엔티티 전부 매칭)
- src/main/java/com/devmatch/common/entity/**        (BaseEntity 이미 있음 - 이전)
- src/main/java/com/devmatch/common/error/**         (신규: ErrorCode, ApiException, GlobalExceptionHandler)
- src/main/java/com/devmatch/common/web/**           (신규: ApiResponse<T>, CursorPage<T>)
- src/main/java/com/devmatch/common/config/RedisConfig.java (신규)
- src/main/java/com/devmatch/common/config/OpenApiConfig.java (신규)
- src/main/java/com/devmatch/common/metric/MetricNames.java (신규 상수만)
- src/test/java/com/devmatch/ContextLoadTest.java    (신규)

건드리지 말 것:
- src/main/java/com/devmatch/common/security/**       (P1 소유)
- src/main/java/com/devmatch/domain/**                (기존 엔티티 - 읽기만)

Flyway 슬롯: V1 만 사용.

요구사항:
1. build.gradle에 `org.flywaydb:flyway-core`, `org.flywaydb:flyway-database-postgresql`, 
   `org.springdoc:springdoc-openapi-starter-webmvc-ui:2.6.0` 추가.
2. common/entity/BaseEntity.java: 기존 common/BaseEntity.java를 entity 하위로 이동 (package 변경). 
   이동 후 기존 파일은 삭제. 기존을 참조하는 엔티티 import 문은 건드리지 않되, 네 작업으로 
   깨지지 않도록 기존 파일도 그대로 두고 entity 하위에도 동일 클래스를 두는 선택지가 있다.
   **결정**: 혼란 방지를 위해 com.devmatch.common.BaseEntity를 그대로 유지. 새 entity 디렉토리는 
   만들지 말 것. (사용자 지시 철회 — 기존 패키지 사용)
3. V1__init.sql: 기존 엔티티(User~ChatMessage + team/chat join 테이블)를 모두 DDL로 작성. 
   컬럼 제약조건, 인덱스 (idx_chat_messages_room_created 포함), user_preferred_roles / project_tech_stacks 
   / chat_room_participants 같은 ElementCollection/ManyToMany 조인 테이블까지 전부 포함.
4. application.yml의 `jpa.hibernate.ddl-auto: validate`는 유지. `spring.flyway.enabled: true`, 
   `baseline-on-migrate: true`, `locations: classpath:db/migration` 추가.
5. application-local.yml: MinIO endpoint-override, Mailhog SMTP 오버라이드, Redis/Postgres localhost 설정.
6. docker-compose.yml: postgres:16, redis:7, elasticsearch:8.14.3(single-node, xpack.security.enabled=false), 
   minio/minio, mailhog/mailhog. 포트는 각각 5432, 6379, 9200, 9000/9001, 1025/8025.
7. ErrorCode enum: USER_NOT_FOUND, PROJECT_NOT_FOUND, UNAUTHORIZED, FORBIDDEN, VALIDATION_FAILED, INTERNAL_ERROR 
   최소 포함. 각각 HttpStatus + 메시지 템플릿.
8. GlobalExceptionHandler: ApiException, MethodArgumentNotValidException, AccessDeniedException, Exception 처리. 
   응답은 ApiResponse.error(code) 형태.
9. RedisConfig: StringRedisTemplate, GenericJackson2JsonRedisSerializer 기반 RedisTemplate<String,Object> 빈 2개.
10. OpenApiConfig: 서버 URL, JWT bearer scheme SecurityScheme 정의.
11. MetricNames 상수: MATCHING_DURATION="matching_score_calculation_duration", 
    SEARCH_DURATION="search_query_duration", CHAT_DELIVERED="chat_message_delivered_total", 
    APPLICATION_TOTAL="application_total", APPLICATION_ACCEPT_RATE="application_accept_rate", 
    NOTIFICATION_SENT="notification_sent_total".
12. ContextLoadTest: @SpringBootTest + Testcontainers(Postgres, Redis) + `spring.profiles.active=test`. 
    src/test/resources/application-test.yml 생성해 테스트 프로파일 설정.

DoD:
- `./gradlew compileJava`가 0 에러
- `./gradlew test --tests ContextLoadTest`가 Testcontainers에서 통과 (Docker 필요)
- `docker compose up -d` 후 각 서비스 헬스체크 OK
- `curl localhost:8080/v3/api-docs` 가 응답

완료 후 `git status` 출력만 보고. 커밋은 하지 마.
```

---

### 6.1 P1 프롬프트

```
역할: Spring Security + OAuth2 Engineer.

목표: GitHub OAuth2 로그인 → 내부 JWT 발급/검증/갱신 + 전역 SecurityConfig.

소유 경로:
- src/main/java/com/devmatch/common/security/**       (신규 전체)
- src/main/java/com/devmatch/common/config/CorsConfig.java
- src/main/java/com/devmatch/infra/oauth/**           (신규 전체)
- src/main/java/com/devmatch/domain/user/AuthController.java
- src/main/java/com/devmatch/domain/user/AuthService.java
- src/main/java/com/devmatch/domain/user/dto/TokenResponse.java
- src/main/java/com/devmatch/domain/user/dto/AuthRefreshRequest.java
- src/main/java/com/devmatch/domain/user/OAuthUserRepository.java (패키지 전용 헬퍼 리파지토리 — User 엔티티 읽기/신규 생성만)
- src/test/java/com/devmatch/common/security/**
- src/test/java/com/devmatch/domain/user/AuthIntegrationTest.java

건드리지 말 것:
- User.java, TechStack.java, 기타 엔티티 (P2가 프로필 확장 담당)
- 다른 도메인 디렉토리

Flyway 슬롯: 사용 안 함 (V2 예약 - 너는 쓰지 말 것).

소비 가능 (P0가 만든 것):
- ApiResponse, ApiException, ErrorCode
- StringRedisTemplate (refresh token 저장)

노출해야 하는 인터페이스 (후속 페이즈가 의존):
- com.devmatch.common.security.JwtService (interface + impl)
  - String issueAccessToken(Long userId, Set<String> roles)
  - String issueRefreshToken(Long userId)
  - Optional<AuthPrincipal> parse(String token)
- com.devmatch.common.security.AuthPrincipal (record {Long userId, Set<String> roles})
- SecurityFilterChain 빈

요구사항:
1. JwtProperties: `@ConfigurationProperties("app.jwt")` — secret, accessTokenTtl, refreshTokenTtl.
2. JwtService: HS256, jjwt 0.12. `parse` 실패 시 Optional.empty(). jti 포함 (refresh rotation용).
3. Refresh token 저장: Redis key `refresh:{userId}:{jti}` = "1", TTL=refresh TTL. /refresh 호출 시 
   기존 jti 삭제 후 새 토큰 발급.
4. JwtAuthenticationFilter: Authorization: Bearer 또는 httpOnly cookie `ACCESS_TOKEN` 둘 다 수용. 
   `OncePerRequestFilter`.
5. SecurityConfig: 
   - csrf disable (JWT), session STATELESS, CORS 활성, formLogin disable
   - permitAll: `/api/auth/**`, `/api/public/**`, `/actuator/health`, `/actuator/prometheus`, 
     `/v3/api-docs/**`, `/swagger-ui/**`, `/ws/**` (STOMP 연결 초기 — STOMP interceptor가 이후 인증)
   - 그 외 authenticated
   - OAuth2 login 활성, userService는 CustomOAuth2UserService, successHandler는 OAuth2SuccessHandler
6. CustomOAuth2UserService: GitHub id/login/email/avatar 추출. User DB에 upsert (없으면 신규 생성; 
   nickname은 login 기반, 중복시 suffix). **GitHub 추가 호출(레포/언어)은 P2의 책임이므로 여기서는 하지 말 것.**
7. OAuth2SuccessHandler: access+refresh 발급 후 프론트 URL `${app.frontend-url}/oauth/callback?at=&rt=`로 
   리다이렉트 + httpOnly 쿠키 동시 설정.
8. AuthController: `POST /api/auth/refresh` (body: refreshToken), `POST /api/auth/logout` (Redis 키 삭제).
9. CorsConfig: `${app.cors.allowed-origins}` 목록.
10. application.yml (수정 금지 - 대신 application-local.yml 또는 별도 프로파일). 너는 **application.yml에 
    추가 블록 쓰는 것만 허용**: `app.frontend-url`, `app.cors.allowed-origins` 기본값. 기존 라인 유지.

테스트:
- JwtServiceTest: issue→parse 라운드트립, 만료/위조 검증
- AuthIntegrationTest: MockMvc + @Testcontainers Redis + `@MockBean` CustomOAuth2UserService, /refresh 시나리오

DoD:
- 로컬에서 GH OAuth 클릭 → 콜백 → JWT 발급 확인 (수동 테스트 스크립트 docs에 포함)
- 보호된 엔드포인트 접근 시 토큰 없으면 401
- refresh rotation 동작

완료 후 `git status`와 새 파일 트리 보고.
```

---

### 6.2 P2 프롬프트

```
역할: User & TechStack Domain Engineer (+ GitHub 통합).

목표: TechStack CRUD/조회, 사용자 프로필 편집, GitHub API 호출로 언어·활동 자동 반영.

소유 경로:
- src/main/java/com/devmatch/domain/techstack/**      (신규 전체)
- src/main/java/com/devmatch/domain/user/UserRepository.java
- src/main/java/com/devmatch/domain/user/UserTechStackRepository.java
- src/main/java/com/devmatch/domain/user/UserService.java
- src/main/java/com/devmatch/domain/user/UserController.java
- src/main/java/com/devmatch/domain/user/UserQueryRepository.java  (Querydsl)
- src/main/java/com/devmatch/domain/user/UserProfileEnricher.java
- src/main/java/com/devmatch/domain/user/dto/**
- src/main/java/com/devmatch/infra/github/**          (신규 전체)
- src/main/resources/db/migration/V3__techstack_seed.sql   (슬롯 V3 예약됨)
- src/test/java/com/devmatch/domain/techstack/**
- src/test/java/com/devmatch/domain/user/**  (Auth 테스트 제외)

건드리지 말 것:
- AuthController/AuthService (P1)
- User.java, UserTechStack.java, TechStack.java 엔티티 자체 (컬럼 추가 금지 — 스키마 고정)
- Project/Team/Chat 도메인

Flyway 슬롯: V3 (V2는 P1 예약 - 사용 안 할 가능성 높지만 점유 금지).

소비 가능:
- AuthPrincipal, JwtService (P1)
- ApiResponse, ApiException (P0)

노출해야 하는 인터페이스:
- UserRepository: findByGithubId, findByEmail
- UserTechStackRepository: findAllByUser(User), findAllByUserId(Long)
- TechStackRepository: findAllByIdIn(Collection<Long>), findByName(String)
- infra.github.GithubActivityService.snapshot(String githubUsername): ActivitySnapshot(commitsLast6Months, repoCount, totalStars, languagesBytes)
- infra.github.GithubApiClient (HTTP 클라이언트 래퍼; RestClient 사용)

요구사항:
1. GithubApiClient: Spring 6 `RestClient`, per-request OAuth token (user의 저장된 토큰 — 
   이번 페이즈에서는 간소화를 위해 `GITHUB_APP_TOKEN` env의 글로벌 토큰 사용, 사용자별 토큰 저장 
   확장 훅만 마련).
2. GithubActivityService: repo list → 언어 맵 + star 합. commits는 `/users/{u}/events` 기반으로 6개월 
   내 PushEvent commit 수 합. 호출 사이 Redis 캐시 `gh:activity:{username}` TTL 1h.
3. TechStack: CRUD (POST는 관리자만 — 지금은 단순히 인증된 사용자 허용, P8에서 role 도입 시 조정). 
   기본 seed V3__techstack_seed.sql에 Java, Kotlin, Spring, React, Node.js, PostgreSQL, Redis, AWS, 
   Docker, TypeScript 등 20개.
4. UserController: GET /api/me, PUT /api/me (bio/portfolio/experienceLevel/preferredRoles), 
   POST /api/me/sync-github (UserProfileEnricher 호출 → UserTechStack upsert: 언어→TechStack name 
   정확 일치하는 것만 자동 추가, proficiency는 bytes 기준 tier).
5. UserQueryRepository: Querydsl로 `findActiveUsersWithTechStacksSince(LocalDateTime)` — P4가 쓸 것.
6. 테스트: WireMock으로 GitHub API 스텁. `sync-github` 결과 UserTechStack 반영 검증.

DoD:
- `PUT /api/me` → 프로필 수정 후 GET 확인
- `POST /api/me/sync-github` → UserTechStack upsert 확인
- V3 마이그레이션으로 tech_stacks 20개 seed
- Flyway migrate + JPA validate 통과
```

---

### 6.3 P3 프롬프트

```
역할: Project/Application/Team Domain Engineer.

목표: 프로젝트 등록/상태전이, 지원 플로우, 수락 시 팀 구성 + 이벤트 발행.

소유 경로:
- src/main/java/com/devmatch/domain/project/**         (엔티티 Project/ProjectRole는 이미 있음 — 수정 
  금지; **ProjectApplication 으로 리네임**: 기존 Application.java 삭제 후 ProjectApplication.java 생성, 
  내부 필드/컬럼명은 동일하게 유지 — `@Table(name="applications")` 유지)
- src/main/java/com/devmatch/domain/team/**            (Team/TeamMember는 있음 - 수정 금지. 신규: 
  TeamRepository, TeamMemberRepository, TeamService, ChatRoomProvisioner 인터페이스)
- src/main/resources/db/migration/V4__project_application_rename.sql    (슬롯 V4)
- src/test/java/com/devmatch/domain/project/**
- src/test/java/com/devmatch/domain/team/**

건드리지 말 것:
- chat, notification, matching, search, pm 디렉토리
- User/UserTechStack/TechStack 엔티티
- common/security

소비 가능:
- UserRepository (P2), AuthPrincipal (P1), ApplicationEventPublisher (Spring)

노출해야 하는 인터페이스:
- ProjectRepository.findAllByStatus, Page<Project> findAllByStatus(s, p)
- ProjectApplicationRepository 기본
- ProjectRoleRepository
- TeamRepository, TeamMemberRepository
- domain.team.ChatRoomProvisioner 인터페이스 (P6 구현)
- domain.project.MatchingTrigger 인터페이스 (P4 구현)
- 이벤트 DTO: ProjectCreatedEvent, ApplicationSubmittedEvent, ApplicationAcceptedEvent, 
  ApplicationRejectedEvent, ProjectRecruitingClosedEvent (package: domain.project.event)

요구사항:
1. ProjectApplication: 기존 Application.java의 내용 그대로 복사 + 클래스명 변경. Application import는 
   프로젝트에 남아있지 않음 (엔티티 생성 초기 상태).
2. V4__project_application_rename.sql: `applications` 테이블은 V1에서 생성됨. 컬럼 변경 없음 — V4는 
   **빈 placeholder 파일**로 두거나 `-- no-op`. 실제로는 클래스명만 바뀜.
3. ProjectService:
   - create: 호스트=현재 사용자, status=RECRUITING, techStackIds 검증, ProjectRole 서브리소스 
     일괄 생성. 트랜잭션 종료 후 ProjectCreatedEvent + matchingTrigger.recomputeForProject(id) 호출.
   - updateStatus 상태전이: RECRUITING→IN_PROGRESS/CLOSED, IN_PROGRESS→COMPLETED.
4. ApplicationService.apply: PENDING 생성 → ApplicationSubmittedEvent 발행. 중복 지원 방지.
5. ApplicationService.accept: ProjectRole.filled++ (count 초과 금지), Team upsert + TeamMember add, 
   ChatRoomProvisioner.provisionTeamRoom(team) 호출, ApplicationAcceptedEvent.
   - ChatRoomProvisioner Bean이 런타임에 없으면 log.warn 후 진행 (P6 미구현 시에도 빌드 통과).
6. ChatRoomProvisioner는 **인터페이스만** 정의. 기본 구현 없음 (`@Autowired(required=false)` 소비).
7. MatchingTrigger 동일 패턴.

테스트:
- ApplicationFlowIntegrationTest: apply → accept → Team/TeamMember 존재, 이벤트 캡처 (`@RecordApplicationEvents`).
- 상태전이 negative 케이스.

DoD:
- `POST /api/projects` → 프로젝트 생성, 이벤트 발행 로그
- `POST /api/projects/{id}/applications` → PENDING
- `POST /api/applications/{id}/accept` → Team/TeamMember 생성, provisioner 호출 시도
```

---

### 6.4 P4 프롬프트

```
역할: Matching & Batch Engineer.

목표: Jaccard 기반 매칭 서비스 + 일 1회 Spring Batch + MatchScore DB/Redis.

소유 경로:
- src/main/java/com/devmatch/domain/matching/**
- src/main/resources/db/migration/V5__match_score.sql   (슬롯 V5)
- src/test/java/com/devmatch/domain/matching/**

건드리지 말 것:
- 다른 도메인 디렉토리 (리파지토리 인터페이스 주입만 허용)
- build.gradle (Spring Batch는 이미 의존성 있음)

소비 가능:
- UserRepository, UserTechStackRepository, UserQueryRepository (P2)
- ProjectRepository (P3), ProjectEventPublisher / 이벤트 (P3)
- GithubActivityService (P2)
- PeerReviewStats (P8, optional — `@Autowired(required=false)` 허용)
- StringRedisTemplate (P0)

노출:
- domain.matching.MatchingService.top(userId, limit): List<MatchResult>
- MatchingTrigger 구현체 (P3 인터페이스)

요구사항:
1. MatchScore 엔티티: userId(Long), projectId(Long), score(double), reasons(`TEXT`, JSON), 
   calculatedAt. PK는 (user_id, project_id).
2. JaccardMatcher: `similarity(Set<Long> a, Set<Long> b)` = |A∩B| / |A∪B|.
3. 점수 공식:
   - techScore = Jaccard(userTechIds, projectTechIds) * 0.4
   - experienceScore: 프로젝트가 요구하는 난이도(없으면 MID 가정) vs 사용자 ExperienceLevel 매핑 → 0.2
   - roleScore: 사용자 preferredRoles ∩ projectRole.role 존재 여부 / project role 수 → 0.2
   - activityScore: (commitsLast6Months normalized [0,1] + platformActivity from PeerReviewStats) * 0.2
   - reasons: 각 항목 기여도 상위 3개.
4. MatchingService.top: Redis `match:user:{userId}` 캐시 (`CursorPage<MatchResult>` JSON). miss 시 
   DB MatchScore에서 상위 N. 그마저도 없으면 **즉석 계산** (fallback).
5. MatchingTrigger.recomputeForProject(projectId): 해당 프로젝트에 대해 전체 활성 사용자를 prefilter 
   (`ProjectTechStack ∩ UserTechStack ≥ 1`) → 점수 계산 → MatchScore upsert → 영향받은 사용자 
   캐시 무효화.
6. 배치: 
   - Job 이름 `dailyMatchingJob`, cron `0 0 3 * * *` (@Scheduled 또는 Spring Batch Quartz 없음; 
     @Scheduled + JobLauncher로 실행).
   - Step 1: 모든 RECRUITING Project 로드 (chunk=50).
   - Step 2: 각 프로젝트 × 활성 사용자(30일 이내 로그인 — P2 Querydsl 메서드 사용) prefilter → 
     계산 → MatchScore upsert. chunk=500 with `Writer`가 Redis pipeline + DB saveAll.
   - Micrometer Timer `MetricNames.MATCHING_DURATION`.
7. MatchingController: `GET /api/me/recommendations?limit=20`.

테스트:
- JaccardMatcherTest: 정답값 유닛.
- MatchingJobIntegrationTest: Spring Batch Test + Testcontainers Postgres/Redis. 미니 시드로 
  예상 상위 프로젝트 검증.

DoD:
- 수동 트리거 `POST /internal/matching/run` (ADMIN 가드) 존재 → MatchScore 생성
- Redis TTL 24h 확인
- 0초 배치 내 1만 유저×1천 프로젝트 처리 가능한 구조 (프리필터 + chunk)
```

---

### 6.5 P5 프롬프트

```
역할: Elasticsearch Search Engineer.

목표: 프로젝트 인덱싱 + 다중매치 검색 + 하이라이트 + 기술스택 자동완성.

소유 경로:
- src/main/java/com/devmatch/domain/search/**
- src/main/java/com/devmatch/infra/search/**
- src/test/java/com/devmatch/domain/search/**

건드리지 말 것:
- Project 엔티티, ProjectService (이벤트 리스너만 붙이고 직접 호출 금지 — @TransactionalEventListener)
- 다른 도메인

소비 가능:
- ProjectRepository (P3), TechStackRepository (P2), ProjectCreatedEvent (P3)

노출:
- `GET /api/projects/search`, `GET /api/tech-stacks/autocomplete`
- (internal) `POST /api/internal/search/reindex` — 관리자 가드

요구사항:
1. ProjectDocument: @Document(indexName = "projects"). 필드: id(keyword), title(text, fields.keyword), 
   description(text), status(keyword), category(keyword), techStacks(keyword array), durationWeeks, 
   startDate, hostNickname(keyword), createdAt.
2. 인덱스 세팅: 한글/영문 edge_ngram analyzer (nori + edge_ngram min=2 max=20). `IndexInitializer` 
   @ApplicationRunner가 템플릿 PUT.
3. ProjectSearchService:
   - search(q, filters, Pageable): multi_match on title^2+description + filter on techStacks/status, 
     highlight title+description.
   - reindexAll()
4. TechStackAutocompleteService: separate index `tech_stacks_autocomplete`. `prefix` completion.
5. 이벤트 리스너: `@TransactionalEventListener(ProjectCreatedEvent)` phase=AFTER_COMMIT → ES 인덱싱.
   실패 시 Redis LIST `search:reindex:retry` push + `@Scheduled` 재시도.

테스트:
- @Testcontainers ElasticsearchContainer(8.14.3), real indexing + search assertion.
- 하이라이트 포함 검증.

DoD:
- `/api/projects/search?q=스프링&tech=Spring` → 결과 + highlight HTML
- `/api/tech-stacks/autocomplete?prefix=re` → ["React", "Redis", ...]
```

---

### 6.6 P6 프롬프트

```
역할: Realtime Chat Engineer (STOMP + S3).

목표: 팀/다이렉트 채팅, Redis 읽음 마커, S3 presigned 업로드.

소유 경로:
- src/main/java/com/devmatch/domain/chat/**            (엔티티 ChatRoom/ChatMessage는 있음 — 수정 가능 
  단 ChatRoom.participants @ManyToMany는 V6에서 별도 ChatRoomParticipant 엔티티로 승격)
- src/main/java/com/devmatch/infra/websocket/**
- src/main/java/com/devmatch/infra/storage/**
- src/main/java/com/devmatch/domain/team/TeamChatRoomProvisioner.java   (ChatRoomProvisioner 구현)
- src/main/resources/db/migration/V6__chat_participant.sql
- src/test/java/com/devmatch/domain/chat/**
- src/test/java/com/devmatch/infra/websocket/**

건드리지 말 것:
- SecurityConfig, JwtService (읽기만)
- 다른 도메인

소비 가능:
- JwtService, AuthPrincipal (P1)
- UserRepository (P2), TeamRepository (P3), ChatRoomProvisioner 인터페이스 (P3)
- StringRedisTemplate (P0)

노출:
- infra.websocket.WsEventPublisher (P7이 사용)

요구사항:
1. V6__chat_participant.sql: `chat_room_participants` 조인 테이블(chat_room_id, user_id, last_read_message_id, 
   joined_at) — 기존 @ManyToMany 조인 테이블을 별도 엔티티로 승격. 데이터 마이그레이션은 `INSERT ... SELECT` 
   (필요시 `chat_room_participants` 기존 내용 유지).
2. ChatRoom 엔티티: @ManyToMany 제거, `List<ChatRoomParticipant> participants` OneToMany로 교체.
3. WebSocketConfig: `/ws` endpoint with SockJS fallback, stompEndpoints, relay는 단일 인스턴스용 simple broker.
4. StompChannelInterceptor: CONNECT 프레임 Authorization 헤더 → JwtService.parse → SimpMessageHeaderAccessor 
   user principal 설정. SUBSCRIBE 시 roomId 권한 검증.
5. ChatWebSocketController: 
   - @MessageMapping("/chat/{roomId}/send") → ChatService.send → `/topic/chat/{roomId}` 발행 + 
     `WsEventPublisher.sendToUser(otherParticipant, "/queue/unread", ...)`.
6. ChatReadTracker (Redis): Set `chat:read:{roomId}:{userId}` = set of messageIds or simple 
   `chat:read:{roomId}:{userId}` = lastReadMessageId (선호 — O(1)).
7. S3PresignedUrlService: `createPutPresignedUrl(ownerUserId, contentType, sizeLimit)`, 
   `createGetPresignedUrl(objectKey)`. AWS SDK v2 Presigner. MinIO와 호환되도록 `forcePathStyle`.
8. 이미지 썸네일: 업로드 완료 콜백 `POST /api/files/confirm` 수신 후 비동기 (@Async) 썸네일 생성 — 
   ImageIO로 리사이즈, S3에 `_thumb` suffix 키로 업로드.
9. TeamChatRoomProvisioner implements ChatRoomProvisioner: team 기반 TEAM 룸 자동 생성.

테스트:
- ChatServiceTest: 단위
- StompIntegrationTest: WebSocketStompClient + Testcontainers Redis + @SpringBootTest(random port)
- S3PresignedUrlServiceTest: Testcontainers MinIO

DoD:
- WS 연결 + 메시지 양방향
- 읽음 마커 Redis 반영
- Presigned URL 발급 → MinIO 업로드 성공
```

---

### 6.7 P7 프롬프트

```
역할: Notification Channels Engineer.

목표: 다중 채널 알림(WS+Mail+Push), Notification 엔티티, 이벤트 리스너.

소유 경로:
- src/main/java/com/devmatch/domain/notification/**   (NotificationType enum은 있음 — 수정 가능)
- src/main/java/com/devmatch/infra/mail/**
- src/main/java/com/devmatch/infra/push/**
- src/main/resources/templates/mail/**
- src/main/resources/db/migration/V7__notifications.sql
- src/test/java/com/devmatch/domain/notification/**

build.gradle: `implementation 'nl.martijndwars:web-push:5.1.1'` 추가 (너만).

건드리지 말 것:
- 다른 도메인, security, chat 구현

소비 가능:
- Application events (P3), MatchingService (P4), WsEventPublisher (P6), UserRepository (P2)

요구사항:
1. Notification 엔티티: id, userId, type(NotificationType), title, content, referenceId(Long), 
   isRead, createdAt.
2. PushSubscription 엔티티: id, userId, endpoint, p256dh, auth, userAgent, createdAt.
3. V7__notifications.sql: 두 테이블 + 인덱스.
4. NotificationService.send(userId, type, payload):
   - DB insert
   - WsChannel.send(userId, notification) 
   - MailChannel.send(user, type, payload) (user.email, Thymeleaf template per type)
   - PushChannel.send(userId, notification) — 사용자의 모든 구독에 VAPID 서명 전송, 410 응답 시 구독 삭제
   - 각 채널은 개별 try/catch + log.warn, 하나 실패해도 다른 채널 계속.
5. 이벤트 리스너:
   - ApplicationSubmittedEvent → 호스트에게 APPLICATION_RECEIVED
   - ApplicationAcceptedEvent → 지원자에게 APPLICATION_ACCEPTED
   - ApplicationRejectedEvent → APPLICATION_REJECTED
   - ProjectRecruitingClosedEvent → 호스트 + 대기 지원자들에게 PROJECT_RECRUITING_CLOSED
   - 채팅 신규 메시지는 P6가 직접 WsEventPublisher 호출하므로 여기서 처리 안 함.
6. 주간 배치 `weeklyRecommendationJob` — 매주 월 9시. 모든 활성 사용자에 대해 `MatchingService.top(5)` → 
   WEEKLY_RECOMMENDATION 메일.
7. Controller:
   - GET /api/me/notifications (cursor), POST /api/me/notifications/{id}/read, 
     POST /api/me/push-subscriptions, DELETE /api/me/push-subscriptions/{id}

테스트:
- Channel fan-out 단위 테스트 (Mockito — 하나 실패해도 나머지 호출).
- MailHog 통합 테스트.
- Events → NotificationService 호출 검증.

DoD:
- 지원 접수 시 DB+WS+Mail(MailHog 수신) 모두 발생
- Push 구독 등록 → 실제 push 전송 로그 (로컬에선 py-vapid로 검증 혹은 로그 충분)
```

---

### 6.8 P8 프롬프트

```
역할: PM Domain Engineer (Kanban + Milestone + GitHub Webhook + Peer Review).

목표: 팀 형성 후 프로젝트 관리 기능 + 완료 후 피어 리뷰.

소유 경로:
- src/main/java/com/devmatch/domain/pm/**
- src/main/resources/db/migration/V8__pm.sql

건드리지 말 것:
- 다른 도메인 엔티티. (project/Project.githubRepo 추가가 필요하면 하지 말고 ProjectWebhook 별도 엔티티로)

소비 가능:
- ProjectRepository, TeamMemberRepository, NotificationService (선택)

노출:
- domain.pm.PeerReviewStats.averageScoreForUser(userId): double  (P4 선택 의존)

요구사항:
1. 엔티티: KanbanBoard(1:1 project), KanbanColumn(board, name, order), KanbanCard(column, title, 
   description, assigneeId, dueDate, order), Milestone(project, title, dueDate, done), 
   CommitLog(projectId, sha, author, message, url, committedAt), PeerReview(projectId, reviewerId, 
   revieweeId, stars 1-5, comment, createdAt — UNIQUE(projectId, reviewerId, revieweeId)), 
   ProjectWebhook(projectId, secret, repoFullName).
2. V8 SQL: 위 전부 + 인덱스.
3. 컨트롤러:
   - 칸반 CRUD (팀원만), 드래그 순서 이동은 `PUT /cards/{id}/move`.
   - 마일스톤 CRUD.
   - `POST /api/webhooks/github/{projectId}` (signature 검증 — HMAC SHA256 ProjectWebhook.secret 
     기반) → PushEvent commits → CommitLog bulk insert.
   - 완료 프로젝트(status=COMPLETED) 팀원들만 `POST /api/projects/{id}/reviews` 가능.
4. PeerReviewStats 구현체 bean 노출 (P4가 activity 점수에 합산).

테스트:
- webhook HMAC 검증 positive/negative
- 칸반 순서 이동 트랜잭션 안정성 (인접 order 재조정)
- PeerReview 유니크 제약

DoD:
- `/api/webhooks/github/{projectId}` PushEvent → CommitLog 저장
- 피어 리뷰 평균이 다음 배치에서 activity에 반영되는지 확인 (P4와 통합 확인 — 수동 포함)
```

---

### 6.9 P9 프롬프트

```
역할: Public API & Observability Engineer.

목표: 공개 API + 커스텀 메트릭 + 구조화 로그 + Sentry.

소유 경로:
- src/main/java/com/devmatch/domain/publicapi/**
- src/main/java/com/devmatch/common/metric/**    (MetricNames 제외한 계측 배선)
- src/main/java/com/devmatch/common/observability/**
- src/main/resources/logback-spring.xml
- build.gradle 의 dependency 블록에 `io.sentry:sentry-spring-boot-starter-jakarta:7.14.0`, 
  `net.logstash.logback:logstash-logback-encoder:8.0` 추가
- src/test/java/com/devmatch/domain/publicapi/**

건드리지 말 것:
- 다른 페이즈 구현 파일 (AOP aspect로 계측할 때는 common/metric/에서 정의하여 프록시로만 개입)

소비 가능:
- ProjectRepository, TechStackRepository, MatchingService, ProjectSearchService, 
  ProjectApplicationRepository

요구사항:
1. 공개 API (인증 없음, SecurityConfig에서 이미 permitAll):
   - GET /api/public/projects?status=RECRUITING&page=&size=
   - GET /api/public/tech-stacks/trending  (최근 30일 프로젝트들의 techStack 빈도 top 20 — Redis 
     캐시 1h)
   - GET /api/public/stats  (total users, total projects, active teams, applications this week)
2. 메트릭 AOP:
   - @Around MatchingService.top* → Timer MATCHING_DURATION
   - @Around ProjectSearchService.search* → Timer SEARCH_DURATION
   - WsEventPublisher.sendToUser (chat만 태그로 구분) → Counter CHAT_DELIVERED
   - ApplicationService.apply → Counter APPLICATION_TOTAL
   - ApplicationService.accept/reject → Gauge or 주기적 계산 APPLICATION_ACCEPT_RATE (최근 7일 
     ratio; Scheduled로 갱신)
   - NotificationService.send → Counter NOTIFICATION_SENT{type, channel}
   - 각 AOP는 `@Pointcut` + 실행 실패 시 catch + 로그만.
3. Structured logging: logback-spring.xml에 LogstashEncoder. `StructuredLogger.event("project_searched", 
   Map.of("userId", uid, "query", q, "hits", n))` 유틸. ProjectSearchService, MatchingService에 
   호출 주입 (AOP로 주입할지 수동 삽입할지 결정 — 수동 삽입 선호, 단 **다른 도메인 파일 수정은 금지**이므로 
   AOP로 수행).
4. Sentry: dsn env, before-send에 user + featureTag MDC 삽입 filter.
5. /actuator/prometheus 노출 (이미 application.yml). tags: service="dev-matching", env=profile.

테스트:
- public API 통합 테스트, /actuator/prometheus에 커스텀 메트릭 이름 존재 확인.

DoD:
- /api/public/* 3종 동작
- /actuator/prometheus에 6개 커스텀 메트릭 노출
- JSON 구조화 로그 출력 확인
```

---

### 6.10 P10 프롬프트

```
역할: Delivery Engineer.

목표: CI/CD 파이프라인, REST Docs, Dockerfile.

소유 경로:
- .github/workflows/ci.yml, cd.yml
- Dockerfile, .dockerignore
- build.gradle (asciidoctor plugin + task)
- src/docs/asciidoc/index.adoc
- scripts/**
- README.md (프로젝트 사용법 — 루트에 신규)

건드리지 말 것:
- 모든 도메인/인프라 코드

요구사항:
1. CI: on push/PR → checkout → setup-java 21 → gradle cache → `./gradlew check asciidoctor`. 
   PR에 REST Docs HTML artifact upload.
2. CD: on tag v* → build jar → docker buildx → push to ghcr → SSH to EC2 → `docker compose pull && up -d`. 
   secrets: SSH_HOST, SSH_KEY, GHCR_TOKEN.
3. Dockerfile: multi-stage (gradle:8.10-jdk21 → eclipse-temurin:21-jre). JAR layered.
4. Asciidoctor:
   - plugin `org.asciidoctor.jvm.convert`
   - test task → outputDir `build/generated-snippets`
   - asciidoctor task input `src/docs/asciidoc`, inputs snippets
   - bootJar가 HTML을 `static/docs/`에 복사
5. README.md: 빠른 시작, compose 명령, OAuth GitHub App 발급 절차, 테스트 실행법.

DoD:
- CI 녹색, PR에 docs.html 첨부
- main 푸시 시 이미지 ghcr에 올라감
- `/docs/index.html` 애플리케이션 응답
```

---

### Critical Files for Implementation

- C:/Users/User/Documents/jaejinu_project/jaejinu_project003_matching_platform/build.gradle
- C:/Users/User/Documents/jaejinu_project/jaejinu_project003_matching_platform/src/main/resources/application.yml
- C:/Users/User/Documents/jaejinu_project/jaejinu_project003_matching_platform/src/main/java/com/devmatch/common/BaseEntity.java
- C:/Users/User/Documents/jaejinu_project/jaejinu_project003_matching_platform/src/main/java/com/devmatch/domain/project/Project.java
- C:/Users/User/Documents/jaejinu_project/jaejinu_project003_matching_platform/src/main/java/com/devmatch/domain/project/Application.java (P3에서 ProjectApplication으로 리네임 예정)