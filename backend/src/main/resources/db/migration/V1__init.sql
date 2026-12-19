CREATE TABLE conversations (
    id         UUID PRIMARY KEY,
    title      VARCHAR(200)             NOT NULL,
    model      VARCHAR(100)             NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE TABLE messages (
    id              UUID PRIMARY KEY,
    conversation_id UUID                     NOT NULL REFERENCES conversations (id) ON DELETE CASCADE,
    role            VARCHAR(20)              NOT NULL,
    content         TEXT                     NOT NULL,
    created_at      TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE INDEX idx_messages_conversation ON messages (conversation_id, created_at);
