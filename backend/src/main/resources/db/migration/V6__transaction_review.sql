-- "Por revisar" inbox: imported purchases start unreviewed; existing rows count as reviewed.
ALTER TABLE financial_transaction ADD COLUMN reviewed BOOLEAN NOT NULL DEFAULT TRUE;
CREATE INDEX ix_transaction_reviewed ON financial_transaction (reviewed);
