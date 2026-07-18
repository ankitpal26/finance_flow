#!/usr/bin/env sh
set -eu

mysql -u root -p < deploy/mysql/00-bootstrap-local.sql
