# 🤝 DevMatch — 개발자 사이드 프로젝트 매칭 플랫폼

> "같이 만들 팀원 구해요" — GitHub 기반 프로필 + 기술 스택 매칭 + 실시간 채팅 + 프로젝트 관리

Spring Boot 3 백엔드. Claude Code의 **Ultra-Planned + Agent Team** 워크플로로 11페이즈 분할 구현 중. 현재 **P0–P5 완료**, P6–P10 남음.

---

## 📌 핵심 컨셉

- 타깃 유저: 개발자. 사이드 프로젝트 팀원을 기술 스택/경험/역할 기반으로 추천받고 즉시 대화 시작.
- GitHub OAuth 로그인 + GitHub API 연동으로 프로필 자동 구성 (레포·사용 언어·최근 커밋).
- Jaccard 유사도 기반 매칭 알고리즘 + Spring Batch 야간 재계산 + Redis 캐싱.
- Elasticsearch 전문 검색, STOMP 실시간 채팅, 멀티채널 알림 (WS + Mail + Web Push).

---

## 🛠 기술 스택

| 계층 | 기술 |
|---|---|
| 런타임 | Java 21, Spring Boot 3.3.4 |
| API | Spring MVC, Validation, OpenAPI (springdoc) |
| 보안 | Spring Security + OAuth2 Client (GitHub), JJWT 0.12 |
| 영속 | Spring Data JPA + Querydsl 5.1, PostgreSQL 16, Flyway |
| 검색 | Spring Data Elasticsearch 5, Elasticsearch 8.14 |
| 캐시/세션 | Spring Data Redis, Redis 7 |
| 배치 | Spring Batch |
| 실시간 | Spring WebSocket (STOMP), SockJS |
| 스토리지 | AWS SDK v2 S3 (로컬 MinIO 호환) |
| 메일 | Spring Mail + Thymeleaf |
| 관측 | Micrometer + Prometheus, Actuator, Sentry (예정) |
| 테스트 | JUnit 5, Mockito, Testcontainers (Postgres/Redis/ES), WireMock, Spring REST Docs (예정) |
| 인프라 | Docker Compose (로컬), GitHub Actions (예정) |

---

## 🗂 도메인 구조

```
com.devmatch
├── DevMatchApplication
├── common/                  # 횡단 인프라
│   ├── entity/BaseEntity
│   ├── error/               # ApiResponse / ErrorCode / ApiException / GlobalExceptionHandler
│   ├── web/                 # ApiResponse, CursorPage
│   ├── security/            # JwtService, SecurityConfig, CookieAuthResolver, AuthPrincipal
│   ├── config/              # CorsConfig, OpenApiConfig, RedisConfig
│   └── metric/              # MetricNames (상수)
├── domain/
│   ├── user/                # User, UserRepository, AuthController, UserController,
│   │                          UserProfileEnricher, Querydsl
│   ├── techstack/           # TechStack CRUD + 자동완성 (DB)
│   ├── project/             # Project, ProjectRole, ProjectApplication, 상태 전이, 이벤트
│   ├── team/                # Team, TeamMember, ChatRoomProvisioner 인터페이스
│   ├── matching/            # MatchScore, JaccardMatcher, MatchingService,
│   │                          Spring Batch Job, @Scheduled 03:00 KST
│   ├── search/              # ES 인덱싱·검색·자동완성·리인덱스 큐
│   ├── chat/                # (P6 WIP) STOMP, 읽음 마커, S3 presigned
│   └── notification/        # (P7) WS + Mail + Web Push
└── infra/
    ├── oauth/               # CustomOAuth2UserService, OAuth2 핸들러
    ├── github/              # GithubApiClient (RestClient), ActivityService
    ├── search/              # ElasticsearchIndexInitializer, 분석기 설정
    ├── storage/             # (P6) S3Presigner
    └── websocket/           # (P6) STOMP 설정, ChannelInterceptor
```

---

## ✅ 완료된 페이즈 (P0–P5, master)

| Phase | 커밋 | 주요 산출물 | 테스트 |
|---|---|---|---|
| **P0 Foundation** | `997d391` | Flyway V1(13 테이블), 공통 유틸, Docker Compose (PostgreSQL + Redis + ES + MinIO + MailHog), Gradle wrapper | 1 |
| **P1 Auth** | `c9bfd63` | GitHub OAuth2 + JWT (access 1h / refresh 7d Redis rotation), SecurityConfig deny-all + permitAll whitelist, CookieAuthResolver, `/api/auth/{refresh,logout,me}` | 16 |
| **P2 TechStack + Profile** | `0e8faac` | TechStack CRUD + 자동완성 (Querydsl ILIKE), V2 seed 41개, GitHub API 연동 (RestClient), `POST /api/me/sync-github`, UserProfileEnricher (언어 auto-tag + 커밋 활동 snapshot Redis 24h) | 34 |
| **P3 Projects/Applications/Teams** | `5b90c7c` | `Application` → `ProjectApplication` 리네임 (V3), 프로젝트 상태 전이 (RECRUITING/IN_PROGRESS/COMPLETED/CLOSED), 지원/수락/거절 플로우, 팀 자동 생성, 5개 도메인 이벤트, `MatchingTrigger`/`ChatRoomProvisioner` 인터페이스 | 56 |
| **P4 Matching** | `93c2ab8` | Jaccard 유사도 (순수 로직), 가중치 (tech 40% / level 20% / role 20% / activity 20%), MatchScore 엔티티 + V4 (UNIQUE user+project, DESC 인덱스), Redis 캐시 24h invalidate-on-write, Spring Batch Job (chunk=50, skip=3) + `@Scheduled(cron="0 0 3 * * *", zone="Asia/Seoul")`, `GET/POST /api/me/recommendations` | 76 |
| **P5 Search** | `2fa581a` | ES 2개 인덱스 (projects, tech_stacks) with edge_ngram + CJK bigram, multi_match + 필터 + 하이라이트, `@TransactionalEventListener(AFTER_COMMIT)` 자동 인덱싱 + Redis LIST 재시도 큐 + 5분 스케줄러 리트라이 (max 3회), `POST /internal/search/reindex/*` 관리 API, `SearchBeanConfiguration`을 `@AutoConfiguration`으로 등록해 ES 빈 의존성 사이클 방지 | **94** |

**현재 누적**: 94개 테스트 통과, Flyway V1–V4, REST 엔드포인트 20여 개, Testcontainers 기반 통합 테스트 (Postgres + Redis + ES 8.14).

### 핵심 API (작동 중)

```
# 인증
GET  /oauth2/authorization/github          # GitHub OAuth 시작
POST /api/auth/refresh                     # 토큰 rotation
POST /api/auth/logout
GET  /api/auth/me

# 유저/기술스택
GET  /api/me/profile                       # 본인 프로필
PUT  /api/me/profile
POST /api/me/sync-github                   # GitHub API로 언어/활동 자동 태깅
GET  /api/tech-stacks/autocomplete?prefix=sp&limit=10
GET  /api/tech-stacks?category=FRAMEWORK&q=spring

# 프로젝트
POST /api/projects                         # 프로젝트 생성
GET  /api/projects?status=RECRUITING&category=WEB&techIds=1,2
POST /api/projects/{id}/applications       # 지원
POST /api/applications/{id}/accept         # 호스트 수락 → 팀/채팅방 자동 생성
POST /api/applications/{id}/reject

# 매칭
GET  /api/me/recommendations?limit=20
POST /api/me/recommendations/recompute

# 검색 (Elasticsearch)
GET  /api/projects/search?q=쇼핑몰&status=RECRUITING&stacks=1,2
GET  /api/tech-stacks/search/autocomplete?prefix=ja
POST /internal/search/reindex/projects
```

---

## 🚧 남은 작업 (P6–P10)

### P6 Chat (STOMP + Redis 읽음 + S3 presigned) — **일부 WIP 보존**
브랜치: `phase/P6-chat-wip` (19개 파일 부분 구현, **빌드 미검증**). 사용량 한도로 에이전트 중단.
- ✅ 파일 작성됨: `ChatRoomParticipant` 엔티티 (@ManyToMany → @OneToMany 승격), Repository 3종, Factory 3종, `ChatReadTracker` (Redis 키 `read:{roomId}:{userId}`), DTO 7종, 이벤트, V5 migration
- ❌ **미완성**: `WebSocketConfig`, `StompChannelInterceptor` (CONNECT JWT 검증), `ChatWebSocketController` (`@MessageMapping`), `ChatService` 완본, `ChatMessageController`, `S3PresignedUrlService`, `S3Config`, `ChatRoomProvisionerImpl` (P3 인터페이스 구현체), `WsEventPublisher` (P7 소비), 테스트 일체
- **재개 지점**: `phase/P6-chat-wip` 체크아웃 후 에이전트를 재기동하여 남은 컴포넌트 채우기. 또는 파일 폐기 후 전면 재구현.

### P7 Notifications — 미착수
- `Notification` + `PushSubscription` 엔티티, V7 migration
- 3채널 팬아웃: `WsChannel`, `MailChannel` (Thymeleaf 템플릿), `PushChannel` (VAPID WebPush)
- 5개 이벤트 수신 → 채널별 송신, 실패 시 부분 성공 유지
- `weekly_recommendation` 배치 (주 1회 매칭 결과 메일)
- 의존: P3 이벤트, P6 `WsEventPublisher`

### P8 Project Management — 미착수
- 칸반 보드 (TODO/IN_PROGRESS/DONE), 마일스톤
- GitHub 레포 webhook → HMAC 검증 → `CommitLog` 자동 적재
- 프로젝트 완료 후 팀원 피어 리뷰 (별점 + 코멘트) → `PeerReviewStats.averageScoreForUser` → P4 매칭 activity 가중치에 피드백 (optional 주입)
- V8 migration
- 의존: P3 완료

### P9 Public API + Observability — 미착수
- `GET /api/public/projects?status=RECRUITING`
- `GET /api/public/tech-stacks/trending`
- `GET /api/public/stats` (플랫폼 통계)
- Micrometer 메트릭 배선 (`P0`에서 이름만 상수화 → P9에서 실제 `Timer`/`Counter` 바인딩): `matching_score_calculation_duration`, `search_query_duration`, `chat_message_delivered_total`, `application_accept_rate`, `notification_sent_total`
- 구조화 로그 (logstash-logback-encoder JSON), MDC user/feature 태깅
- Sentry 연동 + `scope.setUser`/`setTag` 자동화
- 의존: P4, P5, P6, P7 완료

### P10 CI/CD + REST Docs + Dockerfile — 미착수
- `.github/workflows/ci.yml` (build + test + Docker image)
- `.github/workflows/cd.yml` (main 브랜치 → 이미지 push + EC2 배포 트리거)
- `Dockerfile` (멀티스테이지, distroless)
- Asciidoctor plugin + `bootJar`가 `static/docs` 에 REST Docs HTML 복사
- 의존: P9 완료

---

## 🏃 로컬 실행

### 1. 로컬 인프라 기동
```bash
docker compose up -d   # postgres(5432), redis(6379), elasticsearch(9200),
                       # minio(9000/9001), mailhog(1025/8025)
```

### 2. 환경 변수
```bash
cp .env.example .env
# .env 편집:
# GITHUB_CLIENT_ID, GITHUB_CLIENT_SECRET   (OAuth App 생성 후)
# JWT_SECRET (32바이트 이상 랜덤 문자열)
```

### 3. 빌드 + 실행
```bash
./gradlew bootRun --args='--spring.profiles.active=local'
# 또는 IDE 에서 DevMatchApplication 실행 (profile: local)
```

### 4. OpenAPI UI
- <http://localhost:8080/swagger-ui.html>
- <http://localhost:8080/v3/api-docs>

### 5. 테스트
```bash
./gradlew clean test    # 94개 통과 (Testcontainers 포함, Docker Desktop 필수)
```

---

## 🧠 설계 메모

### 에이전트 팀 워크플로
- 각 페이즈는 `phase/P{N}-*` 브랜치에서 격리 작업 후 master 머지.
- 에이전트마다 **소유 파일 glob + "do not touch" 리스트 + 인터페이스 컨트랙트** 명시.
- 엔티티 수정은 최소화 — 정적 팩토리/상태 전이 메서드만 추가. 필드·제약·매핑은 불변.
- 이벤트는 `ApplicationEventPublisher` + `@TransactionalEventListener(AFTER_COMMIT)` 기반 느슨한 결합.

### 주요 설계 결정
1. **`ddl-auto: validate` + Flyway**: 스키마 drift 방지. 각 페이즈는 `V{N}__*.sql` 신규 파일만 추가, 기존 수정 금지.
2. **Jaccard SQL prefilter**: 사용자 × 프로젝트 쌍 O(N·M) 회피. `user_tech_stacks ∩ project_tech_stacks ≥ 1` 후보만 계산.
3. **Match score 이중화**: DB에 최신 스냅샷 (감사/디버깅) + Redis 24h TTL (핫패스 조회).
4. **ES 자동 인덱싱 + 재시도 큐**: `@TransactionalEventListener(AFTER_COMMIT)` → 실패 시 Redis LIST `search:reindex:retry` push → 5분 스케줄러 최대 3회 재시도.
5. **JWT Refresh rotation**: Redis `refresh:{userId}:{jti}` 키. rotate 시 기존 jti 삭제 → 새 jti 발급. 재사용 감지 시 해당 userId의 모든 refresh 전면 폐기.
6. **Optional 인터페이스 주입**: `MatchingTrigger`, `ChatRoomProvisioner`, `PeerReviewStats` 등은 `Optional<T>` DI. 미구현 페이즈 상태에서도 정상 부팅.

### 알려진 기술 부채
- **Factory 클래스의 reflection**: 엔티티 수정 최소화 규칙 준수 위해 private 필드를 reflection으로 세팅. P10 이후 정리 예정.
- **`last_login_at` 컬럼 부재**: P4 매칭 prefilter의 "30일 이내 로그인" 필터 미적용 → 전체 유저 대상.
- **`spring.batch.job.enabled: false`**: 로컬에서 부팅 시 자동 배치 방지. 배치 수동 트리거 수단은 P9에서 관리 API로 제공 예정.
- **WireMock groupId**: 스펙상 `com.github.tomakehurst`는 3.x에서 `org.wiremock`으로 이관. 이미 반영.

---

## 📚 문서

- [`docs/plan/implementation-plan.md`](docs/plan/implementation-plan.md) — 52KB 마스터 플랜 (11페이즈, 인터페이스 컨트랙트, 리스크 레지스터, 에이전트 프롬프트 템플릿)
- [`docs/plan/event-contracts.md`](docs/plan/event-contracts.md) — 도메인 이벤트 목록 + 발행자 + 리스너
- [`docs/plan/progress.md`](docs/plan/progress.md) — 세션 간 진행 상태 트래커

---

## 📈 진행률

```
████████████░░░░░░░░░░░ 5 / 11 phases (45%)
P0 P1 P2 P3 P4 P5 — ■ P6 — P7 P8 P9 P10
■ = WIP 브랜치 보존 (미완성)
```

누적 테스트: **94 passing**
