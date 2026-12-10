#!/usr/bin/env python3
"""Provision one fictional Parent/Driver in a dedicated loopback development database."""
import argparse
import hashlib
import os
from pathlib import Path
import re
import secrets
import stat
import subprocess
import uuid

parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument("role", choices=("parent", "driver"))
parser.add_argument("college")
parser.add_argument("email")
parser.add_argument("outbox", type=Path)
args = parser.parse_args()
college = args.college.upper()
email = args.email.lower()
if not re.fullmatch(r"FICTIONAL[A-Z0-9_-]{1,54}", college) or not re.fullmatch(r"[a-z0-9._+-]{1,64}@[a-z0-9.-]{1,160}\.test", email):
    parser.error("Use an existing fictional college and a fictional .test email.")
outbox = args.outbox
if outbox.is_symlink() or not outbox.is_dir():
    parser.error("Use a private, existing local outbox.")
info = outbox.stat()
if info.st_uid != os.getuid() or stat.S_IMODE(info.st_mode) != 0o700:
    parser.error("The outbox must belong to you and have mode 0700.")
database = os.getenv("PGDATABASE", "")
host = os.getenv("PGHOST", "")
if not re.fullmatch(r"campusride_demo_[A-Za-z0-9_]+", database) or host not in ("127.0.0.1", "::1"):
    parser.error("Set PGHOST to loopback and PGDATABASE to an isolated campusride_demo_ database.")
if os.getenv("PGSERVICE") or os.getenv("PGHOSTADDR"):
    parser.error("Use explicit loopback connection settings, without PGSERVICE or PGHOSTADDR.")

token = secrets.token_urlsafe(32)
digest = hashlib.sha256(token.encode()).hexdigest()
record_id = uuid.uuid4()
role = args.role.upper()
# Every interpolated SQL value is restricted above, a UUID, or lowercase hex.
sql = f"""
WITH account AS (
  INSERT INTO public.portal_accounts
    (id,college_id,account_role,email,display_name,invite_hash,invite_expires_at)
  SELECT '{record_id}', c.id, '{role}', '{email}', 'Fictional {args.role}', '{digest}', now()+interval '24 hours'
  FROM public.colleges c WHERE c.code='{college}' AND c.status='ACTIVE'
    AND current_database() ~ '^campusride_demo_[A-Za-z0-9_]+$'
    AND inet_server_addr() IN ('127.0.0.1'::inet,'::1'::inet)
  ON CONFLICT (account_role,email) DO NOTHING
  RETURNING 1
)
SELECT count(*) FROM account;
"""
filename = outbox / (str(record_id) + ".txt")
fd = os.open(filename, os.O_WRONLY | os.O_CREAT | os.O_EXCL, 0o600)
try:
    with os.fdopen(fd, "w") as file:
        file.write(f"Fictional {role} test invite\nTo: {email}\nUse /create-account?role={args.role} on the local site.\nCode: {token}\n")
        result = subprocess.run(["psql", "-h", host, "-d", database, "-XqAt", "-v", "ON_ERROR_STOP=1"], input=sql, text=True, capture_output=True, check=False)
        if result.returncode or result.stdout.strip() != "1":
            raise ValueError("No account issued. Check the migration, college, email and privileged local database identity.")
except Exception as error:
    filename.unlink(missing_ok=True)
    raise SystemExit(str(error)) from None
print("Fictional role invite saved to your private local outbox.")
