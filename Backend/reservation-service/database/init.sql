-- Optionnel : la base est créée automatiquement au démarrage (createDatabaseIfNotExist=true).
-- Les tables (reservation, reservation_status_history, qr_code, outbox_event) sont créées par Hibernate (ddl-auto: update).
CREATE DATABASE IF NOT EXISTS reservation_db CHARACTER SET utf8mb4;
