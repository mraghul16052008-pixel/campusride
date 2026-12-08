#!/usr/bin/env bash
set -Eeuo pipefail
umask 077
export CAMPUSRIDE_DB_URL=jdbc:postgresql://127.0.0.1:55432/campusride_demo_staging
export CAMPUSRIDE_DB_USER=campusride_runtime CAMPUSRIDE_MIGRATION_USER=campusride_migrator
export CAMPUSRIDE_COOKIE_SECURE=true
export CAMPUSRIDE_FRONTEND_ORIGIN=http://127.0.0.1:5173
export PGHOST=127.0.0.1 PGPORT=55432 PGDATABASE=campusride_demo_staging PGUSER=postgres
stageDir="$(mktemp -d)"
appPid=
trap 'trap - EXIT; if [ -n "$appPid" ]; then kill "$appPid" 2>/dev/null || true; fi; pg_ctl -D "$stageDir/pg" -m fast -w stop >/dev/null 2>&1 || true; rm -rf -- "$stageDir"' EXIT
trap 'exit 143' TERM
trap 'exit 130' INT
export CAMPUSRIDE_OUTBOX_DIR="$stageDir/outbox"
python3 /opt/campusride/staging/check_env.py
pgPass="$stageDir/pgpw"
python3 -c 'import secrets; print(secrets.token_urlsafe(32))' > "$pgPass"
export PGPASSWORD="$(cat "$pgPass")"
initdb --username=postgres --auth=scram-sha-256 --pwfile="$pgPass" --no-locale --encoding=UTF8 -D "$stageDir/pg" >/dev/null
rm -f "$pgPass"
pg_ctl -D "$stageDir/pg" -o "-h 127.0.0.1 -p 55432 -k $stageDir -c shared_buffers=32MB -c max_connections=20" -l "$stageDir/postgres.log" -w start >/dev/null
createdb -p "$PGPORT" "$PGDATABASE"
for sql in lifecycle-roles schedule-writer trip-writer; do
  psql -Xq -v ON_ERROR_STOP=1 -f "/opt/campusride/db/bootstrap-local-$sql.sql"
done
export CAMPUSRIDE_DB_PASSWORD="$(python3 -c 'import secrets; print(secrets.token_urlsafe(32))')"
export CAMPUSRIDE_MIGRATION_PASSWORD="$(python3 -c 'import secrets; print(secrets.token_urlsafe(32))')"
psql -Xq -v ON_ERROR_STOP=1 <<'SQL'
\getenv migration CAMPUSRIDE_MIGRATION_PASSWORD
\getenv runtime CAMPUSRIDE_DB_PASSWORD
SELECT format('ALTER ROLE campusride_migrator PASSWORD %L', :'migration') \gexec
SELECT format('ALTER ROLE campusride_runtime PASSWORD %L', :'runtime') \gexec
SQL
# The JVM and all local-only guards remain loopback-bound.
env -u PGPASSWORD -u CR_STAGING_STUDENT_PASSWORD -u CR_STAGING_STAFF_PASSWORD -u CR_STAGING_PROXY_KEY  java -XX:MaxRAM=384m -Xms48m -Xmx190m -XX:MaxMetaspaceSize=124m -XX:ActiveProcessorCount=2 -jar /opt/campusride/app.jar  --spring.profiles.active=local --server.address=127.0.0.1 --server.port=8080  --server.forward-headers-strategy=framework --spring.datasource.hikari.maximum-pool-size=4 &
appPid=$!
for i in $(seq 1 90); do
  kill -0 "$appPid" 2>/dev/null || exit 1
  if python3 -c 'import urllib.request; urllib.request.urlopen("http://127.0.0.1:8080/actuator/health", timeout=1).close()' 2>/dev/null; then
    break
  fi
  if [ "$i" -eq 90 ]; then echo 'Backend did not become healthy' >&2; exit 1; fi
  sleep 1
done
if ! python3 /opt/campusride/staging/seed.py | PGPASSWORD="$CAMPUSRIDE_MIGRATION_PASSWORD" PGUSER=campusride_migrator psql -Xq -v ON_ERROR_STOP=1 >"$stageDir/seed.log" 2>&1; then
  echo "Fictional account initialization failed" >&2
  exit 1
fi
unset PGPASSWORD CAMPUSRIDE_DB_PASSWORD CAMPUSRIDE_MIGRATION_PASSWORD CR_STAGING_STUDENT_PASSWORD CR_STAGING_STAFF_PASSWORD
python3 /opt/campusride/staging/gateway.py
