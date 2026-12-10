-- Migration V12: Permitir importacao de faturas PDF em import_batches e adicionar controle otimista (@Version) em savings_goals
ALTER TABLE import_batches DROP CONSTRAINT IF EXISTS import_batches_file_type_check;
ALTER TABLE import_batches ADD CONSTRAINT import_batches_file_type_check
    CHECK (file_type IN ('CSV', 'OFX', 'EXCEL', 'PDF'));

ALTER TABLE savings_goals ADD COLUMN IF NOT EXISTS version BIGINT NOT NULL DEFAULT 0;
