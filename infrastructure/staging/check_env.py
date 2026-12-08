import os
import re

if not re.fullmatch(r"[A-Za-z0-9_-]{43,128}", os.environ.get("CR_STAGING_PROXY_KEY", "")):
    raise SystemExit("Configure a random private CR_STAGING_PROXY_KEY before deploying.")
keys = ["CR_STAGING_STUDENT_PASSWORD", "CR_STAGING_STAFF_PASSWORD"]
passwords = [os.environ.get(key, "") for key in keys]
if any(not 24 <= len(p) <= 128 or not p.isascii() or not p.isprintable() for p in passwords):
    raise SystemExit("Configure both fictional login passwords (24–128 printable ASCII characters).")
if passwords[0] == passwords[1]:
    raise SystemExit("Use different fictional student and staff passwords.")
