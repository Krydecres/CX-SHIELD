-- Migration: n3_e4_2_brand_settings
-- SCRUM-276: [E4.2] Tùy biến thương hiệu trang khảo sát (D3-06)
-- Tạo bảng public.brand_settings lưu cấu hình thương hiệu riêng cho từng business.

CREATE TABLE IF NOT EXISTS public.brand_settings (
  id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
  business_id uuid NOT NULL UNIQUE REFERENCES public.businesses(id) ON DELETE CASCADE,
  logo_url text,
  primary_color varchar(7) NOT NULL DEFAULT '#1E40AF',
  thank_you_message text,
  created_at timestamptz NOT NULL DEFAULT now(),
  updated_at timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX IF NOT EXISTS idx_brand_settings_business_id
  ON public.brand_settings (business_id);

ALTER TABLE public.brand_settings ENABLE ROW LEVEL SECURITY;

-- Thành viên đang hoạt động của business được xem cấu hình thương hiệu
DROP POLICY IF EXISTS "brand_settings_select_member" ON public.brand_settings;
CREATE POLICY "brand_settings_select_member"
  ON public.brand_settings
  FOR SELECT
  TO authenticated
  USING (
    EXISTS (
      SELECT 1
      FROM public.business_members bm
      WHERE bm.business_id = brand_settings.business_id
        AND bm.user_id = auth.uid()
        AND bm.status = 'ACTIVE'
    )
  );

-- Chỉ OWNER hoặc MANAGER đang hoạt động của business được thêm/cập nhật cấu hình thương hiệu
DROP POLICY IF EXISTS "brand_settings_insert_admin" ON public.brand_settings;
CREATE POLICY "brand_settings_insert_admin"
  ON public.brand_settings
  FOR INSERT
  TO authenticated
  WITH CHECK (
    EXISTS (
      SELECT 1
      FROM public.business_members bm
      JOIN public.roles r ON r.id = bm.role_id
      WHERE bm.business_id = brand_settings.business_id
        AND bm.user_id = auth.uid()
        AND bm.status = 'ACTIVE'
        AND r.name IN ('OWNER', 'MANAGER')
    )
  );

DROP POLICY IF EXISTS "brand_settings_update_admin" ON public.brand_settings;
CREATE POLICY "brand_settings_update_admin"
  ON public.brand_settings
  FOR UPDATE
  TO authenticated
  USING (
    EXISTS (
      SELECT 1
      FROM public.business_members bm
      JOIN public.roles r ON r.id = bm.role_id
      WHERE bm.business_id = brand_settings.business_id
        AND bm.user_id = auth.uid()
        AND bm.status = 'ACTIVE'
        AND r.name IN ('OWNER', 'MANAGER')
    )
  )
  WITH CHECK (
    EXISTS (
      SELECT 1
      FROM public.business_members bm
      JOIN public.roles r ON r.id = bm.role_id
      WHERE bm.business_id = brand_settings.business_id
        AND bm.user_id = auth.uid()
        AND bm.status = 'ACTIVE'
        AND r.name IN ('OWNER', 'MANAGER')
    )
  );
