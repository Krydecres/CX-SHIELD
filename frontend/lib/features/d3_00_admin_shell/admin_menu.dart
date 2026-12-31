import 'package:flutter/material.dart';

class AdminMenuItem {
  const AdminMenuItem({
    required this.label,
    required this.path,
    required this.icon,
    this.screenCode,
    this.platformOnly = false,
    this.flagKey,
  });

  final String label;
  final String path;
  final IconData icon;

  /// Mã màn hình trong sheet "Màn Hình"; null khi chưa có màn chính thức.
  final String? screenCode;

  /// Chỉ hiển thị cho tài khoản PLATFORM_ADMIN (dùng chung D6-10 / D6-11 / D6-12).
  final bool platformOnly;

  /// D6-12: cờ tính năng chi phối mục menu này; tắt cờ thì ẩn ở mọi khổ màn hình.
  final String? flagKey;
}

/// Menu bên của khung admin dùng chung D3-00 (theo wireframe D3-03 / D3-05).
const adminMenu = [
  AdminMenuItem(
    label: 'Tổng quan',
    path: '/dashboard',
    icon: Icons.dashboard_outlined,
    screenCode: 'D5-01',
  ),
  AdminMenuItem(
    label: 'So sánh chi nhánh',
    path: '/reports/branch-comparison',
    icon: Icons.compare_arrows_outlined,
    screenCode: 'D5-02',
  ),
  AdminMenuItem(
    label: 'AI phân tích phản hồi',
    path: '/reports/ai-feedback',
    icon: Icons.auto_awesome_outlined,
    screenCode: 'D5-03',
  ),
  AdminMenuItem(
    label: 'Bản tin AI',
    path: '/reports/ai-digest',
    icon: Icons.newspaper_outlined,
    screenCode: 'D5-04',
  ),
  AdminMenuItem(
    label: 'Chi nhánh',
    path: '/branches',
    icon: Icons.store_outlined,
    screenCode: 'D3-03',
  ),
  AdminMenuItem(
    label: 'Nhân sự & phân quyền',
    path: '/staff',
    icon: Icons.groups_outlined,
    screenCode: 'D3-04',
  ),
  AdminMenuItem(
    label: 'Cài đặt phễu',
    path: '/funnel/google-place',
    icon: Icons.filter_alt_outlined,
    screenCode: 'D3-05',
  ),
  AdminMenuItem(
    label: 'Kênh đánh giá',
    path: '/funnel/review-platforms',
    icon: Icons.share_outlined,
    screenCode: 'D3-08',
  ),
  AdminMenuItem(
    label: 'Widget đánh giá website',
    path: '/reviews/widgets',
    icon: Icons.widgets_outlined,
    screenCode: 'D2-10',
  ),
  AdminMenuItem(
    label: 'A/B test phễu',
    path: '/funnel/ab-tests',
    icon: Icons.science_outlined,
    screenCode: 'D6-09',
  ),
  AdminMenuItem(
    label: 'Thương hiệu khảo sát',
    path: '/brand-settings',
    icon: Icons.palette_outlined,
    screenCode: 'D3-06',
  ),
  AdminMenuItem(
    label: 'Kênh cảnh báo',
    path: '/alerts/channels',
    icon: Icons.notifications_active_outlined,
    screenCode: 'D4-01',
  ),
  AdminMenuItem(
    label: 'Khiếu nại nội bộ',
    path: '/complaints',
    icon: Icons.support_agent_outlined,
    screenCode: 'D4-04',
  ),
  AdminMenuItem(
    label: 'Đánh giá Google',
    path: '/reviews',
    icon: Icons.star_outline,
    screenCode: 'D4-07',
    flagKey: 'google_review_inbox',
  ),
  AdminMenuItem(
    label: 'Ảnh đánh giá mạng xã hội',
    path: '/reviews/social-image',
    icon: Icons.photo_filter_outlined,
    screenCode: 'D2-11',
  ),
  AdminMenuItem(
    label: 'Tự động trả lời 5★',
    path: '/reviews/auto-reply',
    icon: Icons.auto_awesome_outlined,
    screenCode: 'D4-08',
  ),
  AdminMenuItem(
    label: 'Ngưỡng cảnh báo khủng hoảng',
    path: '/alerts/crisis',
    icon: Icons.warning_amber_rounded,
    screenCode: 'D4-06',
  ),
  AdminMenuItem(
    label: 'Cảnh báo khẩn',
    path: '/alerts/urgent',
    icon: Icons.phone_in_talk_outlined,
    screenCode: 'X4-03',
  ),
  AdminMenuItem(
    label: 'Khách hàng phân nhóm',
    path: '/customers/segments',
    icon: Icons.group_work_outlined,
    screenCode: 'D4-09',
  ),
  AdminMenuItem(
    label: 'Chăm sóc tự động',
    path: '/customers/retention',
    icon: Icons.mark_chat_read_outlined,
    screenCode: 'D4-10',
  ),
  AdminMenuItem(
    label: 'Thống kê giới thiệu',
    path: '/reports/referrals',
    icon: Icons.leaderboard_outlined,
    screenCode: 'D5-07',
  ),
  AdminMenuItem(
    label: 'Khách từng chê quay lại',
    path: '/reports/returning-detractors',
    icon: Icons.replay_circle_filled_outlined,
    screenCode: 'D5-06',
  ),
  AdminMenuItem(
    label: 'Ấn phẩm QR / NFC',
    path: '/print-materials',
    icon: Icons.qr_code_2_outlined,
    screenCode: 'D3-09',
  ),
  AdminMenuItem(
    label: 'Quản lý mã QR',
    path: '/qr-management',
    icon: Icons.qr_code_scanner_outlined,
    screenCode: 'D3-10',
  ),
  AdminMenuItem(
    label: 'Khuyến mãi & quà',
    path: '/promotions',
    icon: Icons.card_giftcard_outlined,
  ),
  AdminMenuItem(
    label: 'Thu ngân đổi quà',
    path: '/cashier',
    icon: Icons.qr_code_scanner_outlined,
    screenCode: 'M2-08',
  ),
  AdminMenuItem(
    label: 'Thành viên',
    path: '/members',
    icon: Icons.loyalty_outlined,
  ),
  AdminMenuItem(
    label: 'Hạng thành viên',
    path: '/members/tiers',
    icon: Icons.workspace_premium_outlined,
  ),
  AdminMenuItem(
    label: 'Chống gian lận',
    path: '/fraud',
    icon: Icons.gpp_maybe_outlined,
    screenCode: 'D3-14',
  ),
  AdminMenuItem(
    label: 'Gói dịch vụ',
    path: '/billing/plans',
    icon: Icons.workspace_premium_outlined,
    screenCode: 'D5-10',
  ),
  AdminMenuItem(
    label: 'Thuê bao & hóa đơn',
    path: '/billing/subscription',
    icon: Icons.receipt_long_outlined,
    screenCode: 'D5-12',
  ),
  AdminMenuItem(
    label: 'Nhật ký thao tác',
    path: '/audit-logs',
    icon: Icons.history_outlined,
    screenCode: 'D5-14',
  ),
  AdminMenuItem(
    label: 'Kết nối POS',
    path: '/pos-integrations',
    icon: Icons.point_of_sale_outlined,
    screenCode: 'D5-08',
  ),
  AdminMenuItem(
    label: 'Doanh thu theo ca',
    path: '/reports/shifts',
    icon: Icons.schedule_outlined,
    screenCode: 'D5-09',
  ),
  AdminMenuItem(
    label: 'KPI & bảng đua',
    path: '/reports/kpi',
    icon: Icons.emoji_events_outlined,
    screenCode: 'D5-05',
  ),
  AdminMenuItem(
    label: 'API Key',
    path: '/api-keys',
    icon: Icons.vpn_key_outlined,
    screenCode: 'D5-13',
  ),
  AdminMenuItem(
    label: 'Bảo mật',
    path: '/settings/security',
    icon: Icons.security_outlined,
    screenCode: 'D6-01',
  ),
  AdminMenuItem(
    label: 'Quyền riêng tư dữ liệu',
    path: '/settings/privacy',
    icon: Icons.privacy_tip_outlined,
    screenCode: 'D5-15',
  ),
  AdminMenuItem(
    label: 'Thiết lập ban đầu',
    path: '/setup/checklist',
    icon: Icons.checklist_outlined,
    screenCode: 'D6-05',
  ),
  AdminMenuItem(
    label: 'Trình tạo khảo sát',
    path: '/survey-builder',
    icon: Icons.assignment_outlined,
    screenCode: 'D6-07',
  ),
  AdminMenuItem(
    label: 'Chỉ số NPS',
    path: '/nps-analytics',
    icon: Icons.analytics_outlined,
    screenCode: 'D6-08',
  ),
  AdminMenuItem(
    label: 'Yêu cầu hỗ trợ',
    path: '/support/tickets',
    icon: Icons.support_agent_outlined,
    screenCode: 'D6-06',
  ),
  AdminMenuItem(
    label: 'Trung tâm Trợ giúp',
    path: '/help',
    icon: Icons.help_outline,
    screenCode: 'D6-04',
  ),
  AdminMenuItem(
    label: 'Thông báo',
    path: '/notifications',
    icon: Icons.notifications_none,
    screenCode: 'X6-01',
  ),
  AdminMenuItem(
    label: 'Cơ sở thuê bao',
    path: '/platform/tenants',
    icon: Icons.business_outlined,
    screenCode: 'D6-10',
    platformOnly: true,
  ),
  AdminMenuItem(
    label: 'Doanh thu SaaS',
    path: '/platform/saas-metrics',
    icon: Icons.insert_chart_outlined,
    screenCode: 'D6-11',
    platformOnly: true,
  ),
  AdminMenuItem(
    label: 'Cờ tính năng & Hỗ trợ',
    path: '/platform/flags',
    icon: Icons.tune,
    screenCode: 'D6-12',
    platformOnly: true,
  ),
  AdminMenuItem(
    label: 'Hỗ trợ nền tảng',
    path: '/platform/support-tickets',
    icon: Icons.room_service_outlined,
    screenCode: 'D6-13',
    platformOnly: true,
  ),
  AdminMenuItem(
    label: 'Cài đặt hệ thống',
    path: '/settings',
    icon: Icons.settings_outlined,
  ),
];

/// Trang thu ngân và nhân viên phục vụ được mở, theo ma trận quyền ở trang Nhân sự.
/// Vai trò không có trong bảng thấy đủ menu; backend chặn API tương ứng (RoleAccessInterceptor).
const _sharedPaths = {'/settings/security', '/support/tickets', '/help', '/notifications'};
const _roleMenus = {
  'CASHIER': {'/cashier', '/members', ..._sharedPaths},
  'SERVER': {'/qr-management', '/print-materials', ..._sharedPaths},
};

/// Trang mở đầu của từng vai trò sau khi đăng nhập.
String homePathFor(String? role) => switch (role) {
      'CASHIER' => '/cashier',
      'SERVER' => '/qr-management',
      _ => '/dashboard',
    };

bool roleCanOpen(String? role, String path) {
  final allowed = _roleMenus[role];
  if (allowed == null) return true;
  final item = menuItemFor(path);
  return item == null ? path != '/today' : allowed.contains(item.path);
}

AdminMenuItem? menuItemFor(String location) {
  // Chọn mục khớp dài nhất, để /reviews/auto-reply sáng đúng mục của nó thay vì /reviews.
  AdminMenuItem? best;
  for (final item in adminMenu) {
    final matches = location == item.path ||
        location.startsWith('${item.path}/') ||
        location.startsWith('${item.path}?');
    if (matches && (best == null || item.path.length > best.path.length)) best = item;
  }
  return best;
}
