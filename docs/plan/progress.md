# DevMatch 진행 상황 (마지막 세션 종료 시점)

최종 업데이트: 2026-04-12

## ✅ 완료된 페이즈 (master 브랜치에 merge 됨)

| Phase | 커밋 | 테스트 누적 | 비고 |
|---|---|---|---|
| P0 Foundation | `997d391` | 1 | Flyway V1 (13 테이블), 공통 유틸, Docker Compose (pg/redis/es/minio/mailhog), Gradle wrapper 8.10.2 |
| P1 Auth | `c9bfd63` | 16 | GitHub OAuth2 + JWT + refresh rotation (Redis), SecurityConfig, CookieAuthResolver |
| P2 TechStack + Profile | `0e8faac` | 34 | TechStack CRUD + autocomplete, GitHub API (RestClient), UserProfileEnricher, V2 seed 41개 |
| P3 Projects/Applications/Teams | `5b90c7c` | 56 | `Application` → `ProjectApplication` 리네임 (V3), 5개 도메인 이벤트, MatchingTrigger/ChatRoomProvisioner 인터페이스 |
| P4 Matching | `93c2ab8` | 76 | Jaccard + 가중치(40/20/20/20), Spring Batch 03:00 KST, Redis 24h 캐시, V4 migration |

**master HEAD**: `29fb7d4` (Merge P4). 모든 중간 페이즈 브랜치 보존 (`phase/P0-foundation` ~ `phase/P4-matching`).

## 🚧 진행 중 / 대기

### P5 Search (Elasticsearch) — **WIP 브랜치 보존**
- **브랜치**: `phase/P5-search-wip` (커밋 `e432b0c`)
- **상태**: 에이전트가 26개 파일 생성 완료, **테스트/빌드 검증 안 됨**. 보고서 수신 전 사용자가 세션 중단.
- **다음 세션 할 일**:
  1. `git checkout phase/P5-search-wip`
  2. `./gradlew clean test` 로 실제 테스트 통과 여부 확인
  3. ES 인덱스 초기화 동작 확인 (Testcontainers Elasticsearch 8.14.3)
  4. 실패 지점 있으면 수정 후 master 머지. 없으면 바로 머지.
  5. 머지 후 `phase/P5-search-wip` 삭제.
- **파일 요약** (26개):
  - `domain/search/`: ProjectDocument, TechStackDocument, 4개 Repository/Service, Controller 3개, EventListener, retry queue/scheduler, reindex service
  - `infra/search/`: ElasticsearchIndexInitializer, AnalyzerSettings, SearchIndexNames
  - `resources/elasticsearch/analyzer-settings.json`
  - 5 test classes

### P6–P10 (미착수)
| Phase | 의존 | 예상 규모 |
|---|---|---|
| P6 Chat (STOMP + Redis + S3) | P3 완료 | 대 |
| P7 Notifications (WS + Mail + WebPush) | P3, P6 완료 | 중 |
| P8 PM (Kanban + webhook + PeerReview) | P3 완료 | 중 |
| P9 Public API + Observability | P4/P5/P6 완료 | 중 |
| P10 CI/CD + REST Docs | P9 완료 | 소 |

## 📌 재개 절차

```bash
cd "C:/Users/User/Documents/jaejinu_project/jaejinu_project003_matching_platform"
git log --oneline | head -15                  # 현재 master 확인
git branch                                     # phase/* 브랜치 목록 확인

# 1. P5 WIP 검증
git checkout phase/P5-search-wip
./gradlew clean test                           # 통과 여부 확인 (Docker Desktop 필요)
# 통과하면:
git checkout master
git merge --no-ff phase/P5-search-wip -m "Merge P5: Search"
git branch -d phase/P5-search-wip

# 2. 이후 P6부터 플랜대로 (docs/plan/implementation-plan.md 섹션 6.6 참고)
```

## 🧩 전체 계획 문서

- **마스터 플랜**: `docs/plan/implementation-plan.md` (52KB, 11 페이즈, 인터페이스 컨트랙트, 리스크, 에이전트 프롬프트 템플릿)
- **이벤트 컨트랙트**: `docs/plan/event-contracts.md`
- **진행 상황(이 문서)**: `docs/plan/progress.md`

## ⚠️ 알려진 이슈 / 기술 부채

1. **reflection 기반 Factory**: P2/P3에서 엔티티 수정 금지 규칙 준수 위해 `TechStackFactory`, `UserTechStackFactory`, `ProjectFactory` 등이 reflection으로 private 필드 세팅. 동작은 하지만 성능/타입세이프 측면에서 리팩터 권장. 정리 페이즈를 P10 이후 B로 잡을 것.
2. **ChatMessage @Index columnList 오타**: `createdAt` (camelCase)로 되어 있으나 실제 SQL은 `created_at`. Hibernate validate 대상이 아니라 현재 무해.
3. **`last_login_at` 컬럼 부재**: P4 매칭 prefilter에서 "30일 이내 로그인" 필터를 적용하지 못함 → 전체 유저 대상 계산. User 엔티티 수정 필요.
4. **`spring.batch.job.enabled: false`**: 배치 자동 실행 방지. 로컬에서 수동 트리거는 `POST /api/me/recommendations/recompute` 사용 (현재 단일 유저 대상만).
5. **WireMock groupId**: 스펙의 `com.github.tomakehurst:wiremock-standalone:3.9.1`는 더 이상 유효하지 않음 → `org.wiremock:wiremock-standalone:3.9.1` 사용 (build.gradle에 적용됨).

## 📊 누적 통계 (P0–P4 기준)

- 커밋 10개 (5 페이즈 × 2: phase 커밋 + merge 커밋)
- 테스트 76개 통과
- 파일 ~160개 생성/수정
- Flyway 마이그레이션 V1–V4
- REST 엔드포인트 ~20개
