CREATE TABLE colleges (
    id UUID PRIMARY KEY,
    code VARCHAR(64) NOT NULL UNIQUE,
    name VARCHAR(200) NOT NULL,
    status VARCHAR(16) NOT NULL CHECK (status IN ('ACTIVE', 'SUSPENDED')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE users (
    id UUID PRIMARY KEY,
    college_id UUID NOT NULL REFERENCES colleges(id),
    email VARCHAR(254) NOT NULL UNIQUE CHECK (email = lower(btrim(email)) AND length(email) > 3),
    password_hash VARCHAR(255),
    status VARCHAR(16) NOT NULL CHECK (status IN ('PENDING', 'ACTIVE', 'SUSPENDED')),
    session_version BIGINT NOT NULL DEFAULT 0 CHECK (session_version >= 0),
    email_verified_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (college_id, id),
    CHECK (status <> 'ACTIVE' OR (password_hash IS NOT NULL AND email_verified_at IS NOT NULL))
);

CREATE TABLE roles (
    code VARCHAR(32) PRIMARY KEY CHECK (code = 'STUDENT')
);
INSERT INTO roles (code) VALUES ('STUDENT');

CREATE TABLE user_roles (
    college_id UUID NOT NULL,
    user_id UUID NOT NULL,
    role_code VARCHAR(32) NOT NULL REFERENCES roles(code),
    PRIMARY KEY (college_id, user_id, role_code),
    FOREIGN KEY (college_id, user_id) REFERENCES users(college_id, id)
);

CREATE TABLE student_profiles (
    id UUID PRIMARY KEY,
    college_id UUID NOT NULL,
    user_id UUID NOT NULL UNIQUE,
    student_number VARCHAR(80) NOT NULL,
    display_name VARCHAR(200) NOT NULL,
    eligibility VARCHAR(16) NOT NULL CHECK (eligibility IN ('APPROVED', 'REVOKED')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (college_id, student_number),
    FOREIGN KEY (college_id, user_id) REFERENCES users(college_id, id)
);

CREATE TABLE account_activation_tokens (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES users(id),
    token_hash CHAR(64) NOT NULL UNIQUE,
    expires_at TIMESTAMPTZ NOT NULL,
    consumed_at TIMESTAMPTZ,
    revoked_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX activation_tokens_user_idx ON account_activation_tokens(user_id);

CREATE TABLE password_reset_tokens (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES users(id),
    token_hash CHAR(64) NOT NULL UNIQUE,
    expires_at TIMESTAMPTZ NOT NULL,
    consumed_at TIMESTAMPTZ,
    revoked_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX password_reset_tokens_user_idx ON password_reset_tokens(user_id);
