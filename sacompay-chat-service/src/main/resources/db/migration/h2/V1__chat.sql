CREATE TABLE chat_session (
 chat_id VARCHAR(64) PRIMARY KEY, owner_id VARCHAR(64) NOT NULL, state VARCHAR(16) NOT NULL,
 next_seq BIGINT DEFAULT 1 NOT NULL, draft_version INTEGER DEFAULT 0 NOT NULL, draft_json CLOB
);
CREATE TABLE chat_message (
 message_id VARCHAR(64) PRIMARY KEY, chat_id VARCHAR(64) NOT NULL REFERENCES chat_session(chat_id),
 seq BIGINT NOT NULL, created_at BIGINT NOT NULL, body_json CLOB NOT NULL,
 CONSTRAINT uq_message_seq UNIQUE(chat_id,seq)
);
CREATE INDEX ix_chat_message_page ON chat_message(chat_id,seq DESC);
CREATE TABLE chat_turn (
 turn_id VARCHAR(64) PRIMARY KEY, chat_id VARCHAR(64) NOT NULL REFERENCES chat_session(chat_id),
 client_message_id VARCHAR(128) NOT NULL, payload_hash VARCHAR(64) NOT NULL, state VARCHAR(16) NOT NULL,
 attempt_token VARCHAR(64) NOT NULL, deadline BIGINT NOT NULL, base_version INTEGER NOT NULL,
 user_message_id VARCHAR(64) NOT NULL REFERENCES chat_message(message_id), replay_json CLOB,
 CONSTRAINT uq_turn_client UNIQUE(chat_id,client_message_id)
);
CREATE INDEX ix_turn_pending ON chat_turn(chat_id,state,deadline);
CREATE TABLE transfer_draft_version (
 draft_id VARCHAR(64) NOT NULL, version INTEGER NOT NULL, chat_id VARCHAR(64) NOT NULL REFERENCES chat_session(chat_id),
 body_json CLOB NOT NULL, PRIMARY KEY(draft_id,version)
);
