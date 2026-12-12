-- 20261125000006_ocr_intake_phase1.sql
-- Phase 1 OCR Intake: additive schema extensions for multi-page receipt scans,
-- invoice-level purchased_at, skipped item reasons, deterministic audit flags,
-- and 24-hour per-fridge quota lookup index.
-- Strictly additive: does not alter confirm_scan, foods, or stock_events.

ALTER TABLE public.scans
  ADD COLUMN IF NOT EXISTS bill_storage_paths text[] NOT NULL DEFAULT '{}'::text[];

ALTER TABLE public.scans
  ADD COLUMN IF NOT EXISTS purchased_at timestamptz;

UPDATE public.scans
SET bill_storage_paths = ARRAY[bill_storage_path]
WHERE bill_storage_path IS NOT NULL
  AND cardinality(bill_storage_paths) = 0;

ALTER TABLE public.scans
  ADD CONSTRAINT chk_scans_storage_paths_max
  CHECK (cardinality(bill_storage_paths) <= 4);

CREATE INDEX IF NOT EXISTS idx_scans_fridge_quota
  ON public.scans (fridge_id, created_at DESC)
  WHERE status IN ('PROCESSING', 'NEEDS_REVIEW', 'CONFIRMED', 'FAILED');

ALTER TABLE public.scan_items
  ADD COLUMN IF NOT EXISTS skip_reason text;

ALTER TABLE public.scan_items
  ADD COLUMN IF NOT EXISTS audit_flags text[] NOT NULL DEFAULT '{}'::text[];

ALTER TABLE public.scan_items
  ADD CONSTRAINT chk_scan_items_skip_reason
  CHECK (
    skip_reason IS NULL
    OR skip_reason IN ('NON_FOOD', 'BAG_OR_FEE', 'DISCOUNT_LINE', 'USER_SKIPPED')
  );

ALTER TABLE public.scan_items
  ADD CONSTRAINT chk_scan_items_skip_reason_status
  CHECK (skip_reason IS NULL OR review_status = 'SKIPPED');

ALTER TABLE public.scan_items
  ADD CONSTRAINT chk_scan_items_audit_flags
  CHECK (
    audit_flags <@ ARRAY[
      'MATH_MISMATCH',
      'MISSING_QTY',
      'MISSING_UNIT',
      'DECIMAL_SHIFT_SUSPECT',
      'DECIMAL_SHIFT_CORRECTED',
      'OVERLAP_SUSPECT',
      'RECEIPT_TOTAL_MISMATCH',
      'UNMATCHED_INGREDIENT'
    ]::text[]
  );
