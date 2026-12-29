-- Optionnel : la base est créée automatiquement au démarrage (createDatabaseIfNotExist=true).
-- Les tables (parking, parking_opening_hours, parking_tariff, parking_attribute, parking_spot, spot_hold,
-- sensor_event, outbox_event) sont créées par Hibernate (ddl-auto: update).
CREATE DATABASE IF NOT EXISTS parking_db CHARACTER SET utf8mb4;
