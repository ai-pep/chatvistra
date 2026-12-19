CREATE TABLE users (
    id            UUID PRIMARY KEY,
    email         VARCHAR(320)             NOT NULL UNIQUE,
    password_hash VARCHAR(100)             NOT NULL,
    created_at    TIMESTAMP WITH TIME ZONE NOT NULL
);

-- Chats created before login existed keep a NULL owner until the first account registers and claims them.
ALTER TABLE conversations ADD COLUMN user_id UUID REFERENCES users (id) ON DELETE CASCADE;

CREATE INDEX idx_conversations_user ON conversations (user_id, updated_at);
