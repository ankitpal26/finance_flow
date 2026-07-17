#!/bin/sh
set -eu

owner_password="${FINANCE_DB_OWNER_PASSWORD:-finance_owner_dev}"
app_password="${FINANCE_DB_APP_PASSWORD:-finance_app_dev}"

psql -v ON_ERROR_STOP=1 \
  --username "$POSTGRES_USER" \
  --dbname "$POSTGRES_DB" \
  --set=owner_password="$owner_password" \
  --set=app_password="$app_password" \
  --set=database_name="$POSTGRES_DB" \
  --set=bootstrap_user="$POSTGRES_USER" <<'EOSQL'
DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'finance_owner') THEN
        CREATE ROLE finance_owner LOGIN;
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'finance_app') THEN
        CREATE ROLE finance_app LOGIN
            NOSUPERUSER NOCREATEDB NOCREATEROLE NOBYPASSRLS;
    END IF;
END
$$;

ALTER ROLE finance_owner PASSWORD :'owner_password';
ALTER ROLE finance_app PASSWORD :'app_password';
ALTER DATABASE :"database_name" OWNER TO finance_owner;
GRANT CONNECT ON DATABASE :"database_name" TO finance_app;
GRANT finance_owner TO :"bootstrap_user";
EOSQL
