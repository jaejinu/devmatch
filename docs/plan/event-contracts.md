# DevMatch — Event Contracts (P3)

Spring `ApplicationEventPublisher` based in-process events. Consumers listen with
`@TransactionalEventListener(phase = AFTER_COMMIT)` so side effects only fire when
the transaction that created the event commits successfully.

## Publishers & Payloads

| Event | Published By | Fields | Phase |
|-------|--------------|--------|-------|
| `ProjectCreatedEvent` | `ProjectService#create` | `projectId`, `hostId` | AFTER_COMMIT |
| `ProjectRecruitingClosedEvent` | `ProjectService#closeRecruiting` | `projectId` | AFTER_COMMIT |
| `ApplicationSubmittedEvent` | `ProjectApplicationService#submit` | `applicationId`, `projectId`, `applicantId`, `hostId` | AFTER_COMMIT |
| `ApplicationAcceptedEvent` | `ProjectApplicationService#accept` | `applicationId`, `projectId`, `teamId`, `applicantId` | AFTER_COMMIT |
| `ApplicationRejectedEvent` | `ProjectApplicationService#reject` | `applicationId`, `projectId`, `applicantId` | AFTER_COMMIT |

## Consumers (future phases)

- **P4 (Matching):** `ProjectCreatedEvent`, `ProjectRecruitingClosedEvent` — recompute scores.
  Also called synchronously via `MatchingTrigger#recomputeForProject` hook.
- **P5 (Search/ES):** `ProjectCreatedEvent`, `ProjectRecruitingClosedEvent` — index / refresh documents.
- **P6 (Chat):** `ApplicationAcceptedEvent` — `ChatRoomProvisioner#provisionTeamRoom` already
  invoked synchronously from `TeamService`; listener adds DM room between host + applicant if needed.
- **P7 (Notification):** all 5 events → emit user-facing notifications
  (submitted → host, accepted/rejected → applicant, created → followers).

## Invariants

- All publishers emit inside `@Transactional` methods. Listeners default to AFTER_COMMIT;
  synchronous hooks (`MatchingTrigger`, `ChatRoomProvisioner`) are invoked within the same tx.
- Events carry only IDs (no entity references) to avoid lazy-init issues and to keep payloads
  compatible with future out-of-process fan-out (e.g. Kafka in a later phase).
