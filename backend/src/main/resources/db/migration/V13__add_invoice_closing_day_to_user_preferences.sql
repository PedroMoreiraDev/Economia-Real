-- =============================================================================
-- V13__add_invoice_closing_day_to_user_preferences.sql
-- Armazena o dia de fechamento da fatura principal (1 a 31) nas preferências do usuário
-- para abrir automaticamente o aplicativo no ciclo da fatura em aberto.
-- =============================================================================

ALTER TABLE user_preferences
    ADD COLUMN invoice_closing_day SMALLINT NULL
        CHECK (invoice_closing_day IS NULL OR (invoice_closing_day >= 1 AND invoice_closing_day <= 31));
