#!/bin/sh
set -eu

database_name="${MYSQL_DATABASE:-finance_flow}"
owner_user="${MYSQL_USER:-finance_owner}"
owner_password="${MYSQL_PASSWORD:-finance_owner_dev}"
app_password="${FINANCE_DB_APP_PASSWORD:-finance_app_dev}"

mysql --protocol=socket -uroot -p"${MYSQL_ROOT_PASSWORD}" <<EOSQL
CREATE USER IF NOT EXISTS '${owner_user}'@'%' IDENTIFIED BY '${owner_password}';
ALTER USER '${owner_user}'@'%' IDENTIFIED BY '${owner_password}';
GRANT ALL PRIVILEGES ON \`${database_name}\`.* TO '${owner_user}'@'%';

CREATE USER IF NOT EXISTS 'finance_app'@'%' IDENTIFIED BY '${app_password}';
ALTER USER 'finance_app'@'%' IDENTIFIED BY '${app_password}';
GRANT SELECT, INSERT, UPDATE, DELETE ON \`${database_name}\`.* TO 'finance_app'@'%';

FLUSH PRIVILEGES;
EOSQL
