-- SCRUM-286 (E11.1): AI phân tích chủ đề góp ý tiêu cực & báo cáo nguyên nhân gốc rễ (D5-03).
-- Bảng feedback_topics, feedback_topic_links, ai_reports đã có; thêm ràng buộc chống trùng và chỉ mục.

create unique index if not exists feedback_topics_business_name_key
  on public.feedback_topics (business_id, lower(name));

create unique index if not exists feedback_topic_links_feedback_topic_key
  on public.feedback_topic_links (feedback_id, topic_id) where feedback_id is not null;

create index if not exists feedback_topic_links_topic_idx on public.feedback_topic_links (topic_id);

create index if not exists ai_reports_business_type_idx on public.ai_reports (business_id, type, created_at desc);
