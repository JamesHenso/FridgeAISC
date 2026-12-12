-- f11_label_seed.sql — FW-F11-A (contract docs/contracts/F11_LABEL_SCAN.md §7.1, §7.4)
-- Tạo sẵn kết quả quét nhãn ở trạng thái NEEDS_REVIEW cho một tài khoản test, để smoke luồng
-- rà soát → xác nhận → lô trong tủ trên Supabase thật mà KHÔNG cần GEMINI_API_KEY.
-- Chạy trên SQL Editor. Dữ liệu là giả lập (merchant "F11 SEED"), không có ảnh: bill_storage_paths rỗng.
-- Chỉ chạy trên tủ test. Khối 3 dọn sạch dữ liệu đã tạo.

-- ===== Phần 1. Kiểm tra schema OCR pha 1 đã có (chỉ đọc) =====
-- Mong đợi: 3 dòng (bill_storage_paths, skip_reason, audit_flags).
SELECT table_name, column_name
FROM information_schema.columns
WHERE table_schema = 'public'
  AND (table_name, column_name) IN (
    ('scans', 'bill_storage_paths'),
    ('scan_items', 'skip_reason'),
    ('scan_items', 'audit_flags')
  )
ORDER BY table_name, column_name;

-- ===== Phần 2. Tạo 3 bản nháp quét nhãn (ghi dữ liệu) =====
-- Đổi email thành tài khoản test (OWNER/EDITOR của tủ đang dùng), rồi chạy cả khối.
BEGIN;
DO $$
DECLARE
  v_email text := 'doi-email-tai-khoan-test@example.com';
  v_uid uuid;
  v_fridge uuid;
  v_scan uuid;
BEGIN
  SELECT id INTO v_uid FROM auth.users WHERE lower(email) = lower(v_email);
  IF v_uid IS NULL THEN
    RAISE EXCEPTION 'Không thấy tài khoản %', v_email;
  END IF;

  SELECT COALESCE(
    (SELECT s.active_fridge_id FROM public.user_settings s WHERE s.user_id = v_uid),
    (SELECT fm.fridge_id FROM public.fridge_members fm WHERE fm.user_id = v_uid AND fm.role IN ('OWNER', 'EDITOR') LIMIT 1)
  ) INTO v_fridge;
  IF v_fridge IS NULL THEN
    RAISE EXCEPTION 'Tài khoản chưa có tủ';
  END IF;

  -- (a) Tem cân đủ thông tin: HSD từ nhãn, khối lượng tịnh, giá (contract §4.1, case meatdeli-full).
  INSERT INTO public.scans (fridge_id, created_by, source_type, status, merchant, ocr_version)
  VALUES (v_fridge, v_uid, 'PRODUCT_LABEL', 'NEEDS_REVIEW', 'F11 SEED', 'f11-seed')
  RETURNING id INTO v_scan;
  INSERT INTO public.scan_items (
    scan_id, line_number, raw_name, name, qty_display, unit_display,
    expiry_date, expiry_source, unit_price_vnd, price_vnd,
    source_type, match_status, review_status, confidence_score
  ) VALUES (
    v_scan, 1, 'THIT BA ROI MEATDELI', 'Thịt ba rọi heo', 0.412, 'kg',
    current_date + 3, 'LABEL', 159000, 65508,
    'PRODUCT_LABEL', 'UNMATCHED', 'PENDING', 0.95
  );

  -- (b) Nhãn chỉ có NSX: HSD trống, cần người dùng nhập (L1).
  INSERT INTO public.scans (fridge_id, created_by, source_type, status, merchant, ocr_version)
  VALUES (v_fridge, v_uid, 'PRODUCT_LABEL', 'NEEDS_REVIEW', 'F11 SEED', 'f11-seed')
  RETURNING id INTO v_scan;
  INSERT INTO public.scan_items (
    scan_id, line_number, raw_name, name, qty_display, unit_display,
    expiry_date, expiry_source, source_type, match_status, review_status, confidence_score
  ) VALUES (
    v_scan, 1, 'BUN TUOI 500G', 'Bún tươi', 1, 'gói',
    NULL, 'NONE', 'PRODUCT_LABEL', 'UNMATCHED', 'PENDING', 0.9
  );

  -- (c) HSD trên nhãn đã qua (L2): vẫn lưu được, UI phải cảnh báo.
  INSERT INTO public.scans (fridge_id, created_by, source_type, status, merchant, ocr_version)
  VALUES (v_fridge, v_uid, 'PRODUCT_LABEL', 'NEEDS_REVIEW', 'F11 SEED', 'f11-seed')
  RETURNING id INTO v_scan;
  INSERT INTO public.scan_items (
    scan_id, line_number, raw_name, name, qty_display, unit_display,
    expiry_date, expiry_source, unit_price_vnd, price_vnd,
    source_type, match_status, review_status, confidence_score
  ) VALUES (
    v_scan, 1, 'DAU HU NON 300G', 'Đậu hũ non', 1, 'hộp',
    current_date - 1, 'LABEL', 12000, 12000,
    'PRODUCT_LABEL', 'UNMATCHED', 'PENDING', 0.93
  );

  RAISE NOTICE 'Đã tạo 3 bản nháp quét nhãn trong tủ %', v_fridge;
END;
$$;
COMMIT;

-- Xem lại (chỉ đọc).
SELECT s.id AS scan_id, s.status, i.name, i.qty_display, i.unit_display, i.expiry_date, i.expiry_source, i.review_status
FROM public.scans s
JOIN public.scan_items i ON i.scan_id = s.id
WHERE s.merchant = 'F11 SEED'
ORDER BY s.created_at DESC;

-- ===== Phần 3. Dọn dẹp sau khi smoke (ghi dữ liệu) =====
-- Xóa các bản nháp seed CHƯA xác nhận (scan_items xóa theo cascade).
-- Lô đã tạo từ bản nháp đã CONFIRMED là dữ liệu tồn kho thật: bỏ đi trên app (F23) thay vì xóa ở đây.
-- DELETE FROM public.scans WHERE merchant = 'F11 SEED' AND status <> 'CONFIRMED';
