CREATE TABLE chat_session (
 chat_id VARCHAR2(64 CHAR) PRIMARY KEY, owner_id VARCHAR2(64 CHAR) NOT NULL, state VARCHAR2(16 CHAR) NOT NULL,
 next_seq NUMBER(19) DEFAULT 1 NOT NULL, draft_version NUMBER(10) DEFAULT 0 NOT NULL, draft_json CLOB
);
CREATE TABLE chat_message (
 message_id VARCHAR2(64 CHAR) PRIMARY KEY, chat_id VARCHAR2(64 CHAR) NOT NULL REFERENCES chat_session(chat_id),
 seq NUMBER(19) NOT NULL, created_at NUMBER(19) NOT NULL, body_json CLOB NOT NULL,
 CONSTRAINT uq_message_seq UNIQUE(chat_id,seq)
);
CREATE INDEX ix_chat_message_page ON chat_message(chat_id,seq DESC);
CREATE TABLE chat_turn (
 turn_id VARCHAR2(64 CHAR) PRIMARY KEY, chat_id VARCHAR2(64 CHAR) NOT NULL REFERENCES chat_session(chat_id),
 client_message_id VARCHAR2(128 CHAR) NOT NULL, payload_hash VARCHAR2(64 CHAR) NOT NULL, state VARCHAR2(16 CHAR) NOT NULL,
 attempt_token VARCHAR2(64 CHAR) NOT NULL, deadline NUMBER(19) NOT NULL, base_version NUMBER(10) NOT NULL,
 user_message_id VARCHAR2(64 CHAR) NOT NULL REFERENCES chat_message(message_id), replay_json CLOB,
 CONSTRAINT uq_turn_client UNIQUE(chat_id,client_message_id)
);
CREATE INDEX ix_turn_pending ON chat_turn(chat_id,state,deadline);
CREATE TABLE transfer_draft_version (
 draft_id VARCHAR2(64 CHAR) NOT NULL, version NUMBER(10) NOT NULL, chat_id VARCHAR2(64 CHAR) NOT NULL REFERENCES chat_session(chat_id),
 body_json CLOB NOT NULL, PRIMARY KEY(draft_id,version)
);
