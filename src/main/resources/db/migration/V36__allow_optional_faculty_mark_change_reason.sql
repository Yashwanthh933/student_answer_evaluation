ALTER TABLE mark_changes
    ALTER COLUMN reason DROP NOT NULL;

ALTER TABLE mark_changes
    DROP CONSTRAINT IF EXISTS mark_changes_reason_check;
