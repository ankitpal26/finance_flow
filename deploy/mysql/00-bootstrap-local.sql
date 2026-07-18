-- Finance Flow local MySQL bootstrap.
-- Development-only passwords are included for local workstations.
-- Run as a local MySQL administrator:
--   mysql -u root -p < deploy/mysql/00-bootstrap-local.sql
--
-- This file creates only the database and database users.
-- Flyway creates and updates all application tables during application startup.

CREATE DATABASE IF NOT EXISTS finance_flow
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
