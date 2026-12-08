-- ==============================================================================
-- E33.3 / D6-06 — bucket lưu ảnh chụp màn hình đính kèm ticket hỗ trợ
-- Chạy được nhiều lần (idempotent).
-- ==============================================================================

INSERT INTO storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
VALUES (
    'ticket-attachments',
    'ticket-attachments',
    TRUE,
    5242880,
    ARRAY['image/png', 'image/jpeg', 'image/webp']
)
ON CONFLICT (id) DO UPDATE SET
    public = TRUE,
    file_size_limit = EXCLUDED.file_size_limit,
    allowed_mime_types = EXCLUDED.allowed_mime_types;

DROP POLICY IF EXISTS ticket_attachments_upload ON storage.objects;
CREATE POLICY ticket_attachments_upload
    ON storage.objects FOR INSERT TO authenticated
    WITH CHECK (bucket_id = 'ticket-attachments');

DROP POLICY IF EXISTS ticket_attachments_read ON storage.objects;
CREATE POLICY ticket_attachments_read
    ON storage.objects FOR SELECT TO anon, authenticated
    USING (bucket_id = 'ticket-attachments');

DROP POLICY IF EXISTS ticket_attachments_delete_own ON storage.objects;
CREATE POLICY ticket_attachments_delete_own
    ON storage.objects FOR DELETE TO authenticated
    USING (bucket_id = 'ticket-attachments' AND owner = (SELECT auth.uid()));
