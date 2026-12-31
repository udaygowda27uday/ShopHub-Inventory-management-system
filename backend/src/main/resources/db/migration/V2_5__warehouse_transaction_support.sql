-- Add warehouse tracking to inventory transactions.
-- Existing transactions remain valid with warehouse_id = NULL.

ALTER TABLE inventory_transaction
    ADD COLUMN warehouse_id BIGINT NULL,
    ADD INDEX idx_inventory_transaction_warehouse_id (warehouse_id),
    ADD CONSTRAINT fk_inventory_transaction_warehouse
        FOREIGN KEY (warehouse_id) REFERENCES warehouse(id);
