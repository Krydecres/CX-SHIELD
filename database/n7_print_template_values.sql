-- E5.1 / E5.3: bổ sung các kiểu ấn phẩm mà màn D3-09 / D3-11 đang dùng nhưng enum print_template chưa có.
-- Chỉ thêm giá trị, không sửa dữ liệu cũ. Chạy lại nhiều lần được.
ALTER TYPE public.print_template ADD VALUE IF NOT EXISTS 'COUNTER_STAND_A5';
ALTER TYPE public.print_template ADD VALUE IF NOT EXISTS 'WINDOW_STICKER';
ALTER TYPE public.print_template ADD VALUE IF NOT EXISTS 'CARD_NFC';
