-- Local session bindings are random server-side identifiers, not cookie values.
CREATE TABLE pass_session_guards (
 binding_id UUID PRIMARY KEY,
 college_id UUID NOT NULL,
 student_profile_id UUID NOT NULL,
 version BIGINT NOT NULL DEFAULT 0,
 UNIQUE (binding_id,college_id,student_profile_id),
 FOREIGN KEY (college_id,student_profile_id) REFERENCES student_profiles(college_id,id)
);
CREATE TABLE student_pass_credentials (
 id UUID PRIMARY KEY,
 binding_id UUID NOT NULL,
 college_id UUID NOT NULL,
 student_profile_id UUID NOT NULL,
 token_hash CHAR(64) NOT NULL UNIQUE CHECK (token_hash ~ '^[0-9a-f]{64}$'),
 session_version BIGINT NOT NULL,
 service_date DATE NOT NULL CHECK (isfinite(service_date)),
 issued_at TIMESTAMPTZ NOT NULL,
 expires_at TIMESTAMPTZ NOT NULL,
 revoked_at TIMESTAMPTZ,
 CHECK (expires_at > issued_at AND expires_at <= issued_at + interval '60 seconds'),
 FOREIGN KEY (binding_id,college_id,student_profile_id) REFERENCES pass_session_guards(binding_id,college_id,student_profile_id),
 FOREIGN KEY (college_id,student_profile_id) REFERENCES student_profiles(college_id,id)
);
CREATE INDEX pass_credentials_binding_active ON student_pass_credentials(binding_id,expires_at) WHERE revoked_at IS NULL;
CREATE INDEX pass_credentials_expiry ON student_pass_credentials(expires_at);
