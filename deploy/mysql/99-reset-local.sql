-- WARNING: this deletes all local Finance Flow data.
-- Run only against a disposable local development database:
--   mysql -u root -p < deploy/mysql/99-reset-local.sql
--
-- This script drops and recreates only the local development database.
-- It leaves users in place and reapplies the local development grants.

DROP DATABASE IF EXISTS finance_flow;

CREATE DATABASE finance_flow
    CHARACTER SET utf8mb4
    COLLATE utf8mb4_0900_ai_ci;

CREATE USER IF NOT EXISTS 'finance_owner'@'localhost' IDENTIFIED BY 'finance_owner_dev';
CREATE USER IF NOT EXISTS 'finance_owner'@'%' IDENTIFIED BY 'finance_owner_dev';
ALTER USER 'finance_owner'@'localhost' IDENTIFIED BY 'finance_owner_dev';
ALTER USER 'finance_owner'@'%' IDENTIFIED BY 'finance_owner_dev';

CREATE USER IF NOT EXISTS 'finance_app'@'localhost' IDENTIFIED BY 'finance_app_dev';
CREATE USER IF NOT EXISTS 'finance_app'@'%' IDENTIFIED BY 'finance_app_dev';
ALTER USER 'finance_app'@'localhost' IDENTIFIED BY 'finance_app_dev';
ALTER USER 'finance_app'@'%' IDENTIFIED BY 'finance_app_dev';

GRANT ALL PRIVILEGES ON finance_flow.* TO 'finance_owner'@'localhost';
GRANT ALL PRIVILEGES ON finance_flow.* TO 'finance_owner'@'%';

GRANT SELECT, INSERT, UPDATE, DELETE ON finance_flow.* TO 'finance_app'@'localhost';
GRANT SELECT, INSERT, UPDATE, DELETE ON finance_flow.* TO 'finance_app'@'%';

FLUSH PRIVILEGES;
