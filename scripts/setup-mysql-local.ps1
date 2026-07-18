$ErrorActionPreference = "Stop"

mysql -u root -p -e "source deploy/mysql/00-bootstrap-local.sql"
