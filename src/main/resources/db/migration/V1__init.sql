-- =========================================================================
-- DevMatch initial schema (P0)
-- Matches JPA entities under com.devmatch.domain.* so that ddl-auto=validate
-- succeeds at boot time.
--
-- Column/time type notes:
--   - BaseEntity uses java.time.LocalDateTime  -> TIMESTAMP (without time zone)
--   - Enumerated(EnumType.STRING)              -> VARCHAR(255)
--   - @Column(length = N)                      -> VARCHAR(N)
--   - Hibernate physical naming: camelCase     -> snake_case
-- =========================================================================

-- -------------------------------------------------------------------------
-- users
-- -------------------------------------------------------------------------
CREATE TABLE users (
    id              BIGSERIAL    PRIMARY KEY,
    email           VARCHAR(255) NOT NULL UNIQUE,
    nickname        VARCHAR(255) NOT NULL UNIQUE,
    avatar_url      VARCHAR(255),
    github_id       VARCHAR(255) UNIQUE,
    github_username VARCHAR(255),
    bio             VARCHAR(1000),
    portfolio       VARCHAR(255),
    experience_level VARCHAR(255),
    created_at      TIMESTAMP    NOT NULL,
    updated_at      TIMESTAMP    NOT NULL
);

-- -------------------------------------------------------------------------
-- user_preferred_roles (ElementCollection of Role enum)
-- Composite PK on (user_id, role)
-- -------------------------------------------------------------------------
CREATE TABLE user_preferred_roles (
    user_id BIGINT       NOT NULL REFERENCES users (id),
    role    VARCHAR(255) NOT NULL,
    PRIMARY KEY (user_id, role)
);

-- -------------------------------------------------------------------------
-- tech_stacks
-- -------------------------------------------------------------------------
CREATE TABLE tech_stacks (
    id         BIGSERIAL    PRIMARY KEY,
    name       VARCHAR(255) NOT NULL UNIQUE,
    category   VARCHAR(255) NOT NULL,
    icon_url   VARCHAR(255),
    created_at TIMESTAMP    NOT NULL,
    updated_at TIMESTAMP    NOT NULL
);

-- -------------------------------------------------------------------------
-- user_tech_stacks
-- -------------------------------------------------------------------------
CREATE TABLE user_tech_stacks (
    id            BIGSERIAL    PRIMARY KEY,
    user_id       BIGINT       NOT NULL REFERENCES users (id),
    tech_stack_id BIGINT       NOT NULL REFERENCES tech_stacks (id),
    proficiency   VARCHAR(255) NOT NULL,
    created_at    TIMESTAMP    NOT NULL,
    updated_at    TIMESTAMP    NOT NULL,
    CONSTRAINT uk_user_tech_stacks_user_tech UNIQUE (user_id, tech_stack_id)
);

-- -------------------------------------------------------------------------
-- projects
-- -------------------------------------------------------------------------
CREATE TABLE projects (
    id              BIGSERIAL    PRIMARY KEY,
    host_id         BIGINT       NOT NULL REFERENCES users (id),
    title           VARCHAR(255) NOT NULL,
    description     TEXT,
    status          VARCHAR(255) NOT NULL,
    category        VARCHAR(255),
    duration_weeks  INTEGER,
    start_date      DATE,
    created_at      TIMESTAMP    NOT NULL,
    updated_at      TIMESTAMP    NOT NULL
);

-- -------------------------------------------------------------------------
-- project_tech_stacks (ElementCollection of Long ids)
-- Note: entity holds Set<Long> with @Column(name = "tech_stack_id") so no FK.
-- -------------------------------------------------------------------------
CREATE TABLE project_tech_stacks (
    project_id    BIGINT NOT NULL REFERENCES projects (id),
    tech_stack_id BIGINT NOT NULL,
    PRIMARY KEY (project_id, tech_stack_id)
);

-- -------------------------------------------------------------------------
-- project_roles
-- -------------------------------------------------------------------------
CREATE TABLE project_roles (
    id          BIGSERIAL    PRIMARY KEY,
    project_id  BIGINT       NOT NULL REFERENCES projects (id),
    role        VARCHAR(255) NOT NULL,
    count       INTEGER      NOT NULL,
    filled      INTEGER      NOT NULL,
    description VARCHAR(500),
    created_at  TIMESTAMP    NOT NULL,
    updated_at  TIMESTAMP    NOT NULL
);

-- -------------------------------------------------------------------------
-- applications (P3 will rename to project_applications via V4)
-- -------------------------------------------------------------------------
CREATE TABLE applications (
    id           BIGSERIAL    PRIMARY KEY,
    project_id   BIGINT       NOT NULL REFERENCES projects (id),
    applicant_id BIGINT       NOT NULL REFERENCES users (id),
    role_id      BIGINT       NOT NULL REFERENCES project_roles (id),
    status       VARCHAR(255) NOT NULL,
    message      VARCHAR(1000),
    created_at   TIMESTAMP    NOT NULL,
    updated_at   TIMESTAMP    NOT NULL
);

-- -------------------------------------------------------------------------
-- teams
-- -------------------------------------------------------------------------
CREATE TABLE teams (
    id         BIGSERIAL PRIMARY KEY,
    project_id BIGINT    NOT NULL UNIQUE REFERENCES projects (id),
    created_at TIMESTAMP NOT NULL,
    updated_at TIMESTAMP NOT NULL
);

-- -------------------------------------------------------------------------
-- team_members
-- -------------------------------------------------------------------------
CREATE TABLE team_members (
    id         BIGSERIAL    PRIMARY KEY,
    team_id    BIGINT       NOT NULL REFERENCES teams (id),
    user_id    BIGINT       NOT NULL REFERENCES users (id),
    role       VARCHAR(255) NOT NULL,
    created_at TIMESTAMP    NOT NULL,
    updated_at TIMESTAMP    NOT NULL,
    CONSTRAINT uk_team_members_team_user UNIQUE (team_id, user_id)
);

-- -------------------------------------------------------------------------
-- chat_rooms
-- -------------------------------------------------------------------------
CREATE TABLE chat_rooms (
    id         BIGSERIAL    PRIMARY KEY,
    type       VARCHAR(255) NOT NULL,
    created_at TIMESTAMP    NOT NULL,
    updated_at TIMESTAMP    NOT NULL
);

-- -------------------------------------------------------------------------
-- chat_room_participants (ManyToMany join table; promoted to entity in P6)
-- -------------------------------------------------------------------------
CREATE TABLE chat_room_participants (
    chat_room_id BIGINT NOT NULL REFERENCES chat_rooms (id),
    user_id      BIGINT NOT NULL REFERENCES users (id),
    PRIMARY KEY (chat_room_id, user_id)
);

-- -------------------------------------------------------------------------
-- chat_messages
-- -------------------------------------------------------------------------
CREATE TABLE chat_messages (
    id           BIGSERIAL    PRIMARY KEY,
    chat_room_id BIGINT       NOT NULL REFERENCES chat_rooms (id),
    sender_id    BIGINT       NOT NULL REFERENCES users (id),
    content      TEXT         NOT NULL,
    type         VARCHAR(255) NOT NULL,
    created_at   TIMESTAMP    NOT NULL,
    updated_at   TIMESTAMP    NOT NULL
);

CREATE INDEX idx_chat_messages_room_created
    ON chat_messages (chat_room_id, created_at);
