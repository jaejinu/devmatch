# DevMatch 진행 상황

최종 업데이트: 2026-04-12

## ✅ 완료된 페이즈 (master)

| Phase | 커밋 | 테스트 누적 | 비고 |
|---|---|---|---|
| P0 Foundation | `997d391` | 1 | Flyway V1 (13 테이블), 공통 유틸, Docker Compose (pg/redis/es/minio/mailhog), Gradle wrapper 8.10.2 |
| P1 Auth | `c9bfd63` | 16 | GitHub OAuth2 + JWT + refresh rotation (Redis), SecurityConfig, CookieAuthResolver |
| P2 TechStack + Profile | `0e8faac` | 34 | TechStack CRUD + autocomplete, GitHub API (RestClient), UserProfileEnricher, V2 seed 41개 |
| P3 Projects/Applications/Teams | `5b90c7c` | 56 | `Application` → `ProjectApplication` 리네임 (V3), 5개 도메인 이벤트, MatchingTrigger/ChatRoomProvisioner 인터페이스 |
| P4 Matching | `93c2ab8` | 76 | Jaccard + 가중치(40/20/20/20), Spring Batch 03:00 KST, Redis 24h 캐시, V4 migration |
| **P5 Search (Elasticsearch)** | `2fa581a` + `51d1b3f` fix | **94** | 2 indexes with edge_ngram + CJK bigram, multi_match + 하이라이트, AFTER_COMMIT 자동 인덱싱, retry queue (Redis LIST, max 3), SearchBeanConfiguration을 @AutoConfiguration으로 승격 |

**master HEAD**: `2fa581a` Merge P5.

## 🚧 진행 중 — P6 Chat (부분 완성 WIP)

- **브랜치**: `phase/P6-chat-wip` (커밋 `485a614`)
- **상태**: 에이전트가 사용량 한도(8am Asia/Seoul 리셋)에 걸려 중단. 19개 파일 부분 구현.
- **완성된 부분**:
  - `ChatRoomParticipant` 엔티티 (@ManyToMany → @OneToMany 승격)
  - 3 repositories (ChatRoom/ChatRoomParticipant/ChatMessage)
  - 3 factories (reflection 패턴 유지)
  - `ChatReadTracker` (Redis 키 `read:{roomId}:{userId}`)
  - 7 DTOs (ChatMessageRequest/Response, ChatRoomResponse, 파일 업로드 presigned URL DTO 등)
  - `ChatMessageSentEvent`
  - V5 migration (`chat_room_participants` 조인 테이블 구조 승격)
- **누락된 부분**:
  - `WebSocketConfig` (@EnableWebSocketMessageBroker)
  - `StompChannelInterceptor` (CONNECT 프레임 JWT 검증)
  - `ChatWebSocketController` (@MessageMapping)
  - `ChatService` 완본
  - `ChatMessageController` (REST 히스토리/업로드 URL)
  - `S3PresignedUrlService`, `S3Config`, `S3Properties`
  - `ChatRoomProvisionerImpl` (P3 인터페이스 구현체)
  - `WsEventPublisher` (P7이 소비할 인터페이스)
  - 모든 테스트
- **빌드 검증**: **안 됨** — 불완전한 상태로 `./gradlew test` 실패 예상
- **재개 방법**: `git checkout phase/P6-chat-wip` → 에이전트 재기동하여 누락 컴포넌트 완성. 프롬프트 템플릿은 `docs/plan/implementation-plan.md` 참고.

## 📋 미착수

| Phase | 의존 | 예상 규모 | 주요 산출물 |
|---|---|---|---|
| P7 Notifications | P3, P6 | 중 | Notification/PushSubscription 엔티티, WS/Mail/Push 채널 fan-out, Thymeleaf 메일 템플릿, VAPID 키, weekly_recommendation 배치 |
| P8 PM | P3 | 중 | Kanban (KanbanColumn/Card), Milestone, CommitLog, PeerReview, GitHub webhook HMAC 검증 |
| P9 Public API + Observability | P4/P5/P6/P7 | 중 | 공개 API 3종, Micrometer Timer/Counter 바인딩, 구조화 로그 (logstash-encoder), Sentry, MDC |
| P10 CI/CD + REST Docs | P9 | 소 | `.github/workflows/{ci,cd}.yml`, Dockerfile, Asciidoctor REST Docs, 배포 스크립트 |

## 📌 재개 절차

```bash
cd "C:/Users/User/Documents/jaejinu_project/jaejinu_project003_matching_platform"
git log --oneline | head -15
git branch    # phase/P6-chat-wip 존재 확인

# 1. P6 재개
git checkout phase/P6-chat-wip
# 에이전트 재기동 (docs/plan/implementation-plan.md 섹션 6.7 참고해 프롬프트 조립)
# 누락 컴포넌트 완성 후 ./gradlew clean test 통과시켜 master 머지

# 2. P7부터 순차 진행
```

## 🧩 전체 계획 문서

- **마스터 플랜**: `docs/plan/implementation-plan.md` (52KB)
- **이벤트 컨트랙트**: `docs/plan/event-contracts.md`
- **프로젝트 README**: `../../README.md`

## ⚠️ 알려진 이슈 / 기술 부채

1. **Reflection 기반 Factory** (TechStackFactory, UserTechStackFactory, ProjectFactory 등) — 엔티티 수정 금지 규칙 준수용 우회. P10 이후 정리 예정.
2. **ChatMessage @Index columnList camelCase 오타** (`createdAt` vs 실제 `created_at`) — Hibernate validate 대상 아니라 무해.
3. **`last_login_at` 컬럼 부재** → P4 매칭 prefilter의 "30일 이내 로그인" 필터 미적용, 전체 유저 대상.
4. **`spring.batch.job.enabled: false`** 로 자동 배치 방지. 수동 트리거 `POST /api/me/recommendations/recompute`.
5. **WireMock**: `org.wiremock:wiremock-standalone:3.9.1` (원 스펙 groupId `com.github.tomakehurst`는 폐기됨, 이미 반영).
6. **`SearchBeanConfiguration`** 을 `@AutoConfiguration`으로 승격 + `META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports` 등록 (P5 fix) — 클래스 레벨 `@ConditionalOnBean`은 auto-config 에서만 신뢰 가능.

## 📊 누적 통계 (P0–P5)

- 커밋 15개 (6 페이즈 × commit+merge + fix + WIP + docs)
- 테스트 **94개** 통과 (Testcontainers Postgres + Redis + ES 8.14 포함)
- Flyway migration V1–V4 적용
- REST 엔드포인트 20여 개 + ES 검색 API
