-- Optionnel : la base est créée automatiquement au démarrage (createDatabaseIfNotExist=true).
-- Les tables (payment, payment_transaction, invoice, refund) sont créées par Hibernate (ddl-auto: update).
CREATE DATABASE IF NOT EXISTS payment_db CHARACTER SET utf8mb4;
