-- =============================================================================
-- V11__add_settlement_date_index_and_card_import.sql
-- Otimiza consultas em regime de Caixa (settlement_date) e prepara lotes de
-- importação para suportar faturas vinculadas diretamente a cartões de crédito.
-- =============================================================================

CREATE INDEX IF NOT EXISTS idx_trans_user_settlement_date
    ON transactions(user_id, settlement_date DESC);

ALTER TABLE import_batches
    ALTER COLUMN account_id DROP NOT NULL;

ALTER TABLE import_batches
    ADD COLUMN IF NOT EXISTS credit_card_id UUID NULL REFERENCES credit_cards(id) ON DELETE CASCADE;

CREATE INDEX IF NOT EXISTS idx_import_batches_card_id
    ON import_batches(credit_card_id);
