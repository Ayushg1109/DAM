CREATE TABLE app_user_identity (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL,
    provider VARCHAR(100) NOT NULL,
    subject VARCHAR(255) NOT NULL,
    email VARCHAR(320),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_app_user_identity_user
        FOREIGN KEY (user_id) REFERENCES app_user (id)
        ON DELETE CASCADE,
    CONSTRAINT uq_app_user_identity_provider_subject
        UNIQUE (provider, subject),
    CONSTRAINT uq_app_user_identity_user_provider
        UNIQUE (user_id, provider)
);

CREATE INDEX idx_app_user_identity_user_id
    ON app_user_identity (user_id);
