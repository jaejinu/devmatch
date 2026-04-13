-- =========================================================================
-- P6: Promote chat_room_participants from ManyToMany join table to entity,
-- add chat_rooms.team_project_id for idempotent TEAM room provisioning.
-- =========================================================================

-- -------------------------------------------------------------------------
-- chat_room_participants: add surrogate PK, audit columns, last_read_message_id
-- -------------------------------------------------------------------------
ALTER TABLE chat_room_participants DROP CONSTRAINT chat_room_participants_pkey;
ALTER TABLE chat_room_participants ADD COLUMN id BIGSERIAL;
ALTER TABLE chat_room_participants ADD PRIMARY KEY (id);
ALTER TABLE chat_room_participants
    ADD CONSTRAINT uq_chat_room_participant UNIQUE (chat_room_id, user_id);

ALTER TABLE chat_room_participants ADD COLUMN joined_at TIMESTAMP NOT NULL DEFAULT NOW();
ALTER TABLE chat_room_participants ADD COLUMN last_read_message_id BIGINT;
ALTER TABLE chat_room_participants ADD COLUMN created_at TIMESTAMP NOT NULL DEFAULT NOW();
ALTER TABLE chat_room_participants ADD COLUMN updated_at TIMESTAMP NOT NULL DEFAULT NOW();

CREATE INDEX idx_chat_room_participants_user ON chat_room_participants (user_id);

-- -------------------------------------------------------------------------
-- chat_rooms.team_project_id: nullable, unique for idempotent TEAM room lookup
-- -------------------------------------------------------------------------
ALTER TABLE chat_rooms ADD COLUMN team_project_id BIGINT;
ALTER TABLE chat_rooms
    ADD CONSTRAINT uq_chat_rooms_team_project UNIQUE (team_project_id);
