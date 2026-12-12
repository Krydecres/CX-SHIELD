-- SCRUM-280 (E9.2): Danh sách khách hàng phân nhóm (Customer Segment Hub - D4-09)
-- Lưu ý: Chỉ lưu migration trong repository, không tự động apply lên môi trường thật.

CREATE TABLE IF NOT EXISTS customer_segments (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    business_id UUID NOT NULL,
    branch_id UUID,
    customer_id UUID,
    customer_name TEXT,
    customer_phone TEXT,
    segment TEXT NOT NULL CHECK (segment IN ('PROMOTERS', 'DETRACTORS')),
    last_rating INTEGER CHECK (last_rating BETWEEN 1 AND 5),
    complaint_count INTEGER NOT NULL DEFAULT 0,
    last_interaction_at TIMESTAMPTZ DEFAULT CURRENT_TIMESTAMP,
    created_at TIMESTAMPTZ DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ DEFAULT CURRENT_TIMESTAMP
);

-- Bổ sung cột còn thiếu nếu bảng customer_segments đã tồn tại từ schema cũ (SCRUM-553)
ALTER TABLE customer_segments
    ADD COLUMN IF NOT EXISTS business_id UUID,
    ADD COLUMN IF NOT EXISTS branch_id UUID,
    ADD COLUMN IF NOT EXISTS customer_id UUID,
    ADD COLUMN IF NOT EXISTS customer_name TEXT,
    ADD COLUMN IF NOT EXISTS customer_phone TEXT,
    ADD COLUMN IF NOT EXISTS segment TEXT,
    ADD COLUMN IF NOT EXISTS last_rating INTEGER,
    ADD COLUMN IF NOT EXISTS complaint_count INTEGER NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS last_interaction_at TIMESTAMPTZ DEFAULT CURRENT_TIMESTAMP,
    ADD COLUMN IF NOT EXISTS created_at TIMESTAMPTZ DEFAULT CURRENT_TIMESTAMP,
    ADD COLUMN IF NOT EXISTS updated_at TIMESTAMPTZ DEFAULT CURRENT_TIMESTAMP;

CREATE INDEX IF NOT EXISTS idx_customer_segments_business_segment
    ON customer_segments (business_id, segment);

CREATE INDEX IF NOT EXISTS idx_customer_segments_branch
    ON customer_segments (branch_id);

CREATE INDEX IF NOT EXISTS idx_customer_segments_phone
    ON customer_segments (customer_phone);
