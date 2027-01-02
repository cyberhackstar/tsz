ALTER TABLE payments ADD COLUMN added_days integer,
  ADD COLUMN refunded boolean NOT NULL DEFAULT false,
  ADD COLUMN refund_of bigint UNIQUE REFERENCES payments(id),
  ADD COLUMN refund_reason varchar(200);
