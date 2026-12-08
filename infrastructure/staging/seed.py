"""One-shot fictional identity seed for the isolated database in run.sh."""
import hashlib
import os
import secrets

def digest(name):
    # Matches Pbkdf2PasswordEncoder.defaultsForSpringSecurity_v5_8().
    salt = secrets.token_bytes(16)
    value = hashlib.pbkdf2_hmac("sha256", os.environ[name].encode("ascii"), salt, 310_000)
    return (salt + value).hex()

student = digest("CR_STAGING_STUDENT_PASSWORD")
staff = digest("CR_STAGING_STAFF_PASSWORD")
print(f"""
BEGIN;
DO $$ BEGIN
  IF current_database() <> 'campusride_demo_staging'
    OR current_user <> 'campusride_migrator'
    OR inet_server_addr() IS DISTINCT FROM '127.0.0.1'::inet
    OR EXISTS (SELECT 1 FROM colleges) THEN
    RAISE EXCEPTION 'Seed requires a fresh, dedicated staging database';
  END IF;
END $$;
INSERT INTO colleges (id,code,name,status)
VALUES ('d0800000-0000-4000-8000-000000000001','FICTIONAL-STAGING','CampusRide Test College','ACTIVE');
INSERT INTO users (id,college_id,email,password_hash,status,email_verified_at)
VALUES ('d0800000-0000-4000-8000-000000000002','d0800000-0000-4000-8000-000000000001','student@campusride.test','{student}','ACTIVE',now());
INSERT INTO student_profiles (id,college_id,user_id,student_number,display_name,eligibility)
VALUES (gen_random_uuid(),'d0800000-0000-4000-8000-000000000001','d0800000-0000-4000-8000-000000000002','STAGING-001','Staging Student','APPROVED');
INSERT INTO user_roles (college_id,user_id,role_code)
VALUES ('d0800000-0000-4000-8000-000000000001','d0800000-0000-4000-8000-000000000002','STUDENT');
INSERT INTO staff_accounts (id,college_id,email,display_name,password_hash,status,email_verified_at)
VALUES ('d0800000-0000-4000-8000-000000000003','d0800000-0000-4000-8000-000000000001','staff@campusride.test','Staging Transport Admin','{staff}','ACTIVE',now());
INSERT INTO staff_role_grants (id,college_id,staff_id,role_code)
VALUES (gen_random_uuid(),'d0800000-0000-4000-8000-000000000001','d0800000-0000-4000-8000-000000000003','TRANSPORT_ADMIN');
COMMIT;
""")
