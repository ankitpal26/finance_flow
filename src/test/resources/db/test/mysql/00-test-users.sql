CREATE USER IF NOT EXISTS 'finance_app'@'%' IDENTIFIED BY 'finance_app_dev';
ALTER USER 'finance_app'@'%' IDENTIFIED BY 'finance_app_dev';
GRANT SELECT, INSERT, UPDATE, DELETE ON finance_flow.* TO 'finance_app'@'%';
FLUSH PRIVILEGES;
