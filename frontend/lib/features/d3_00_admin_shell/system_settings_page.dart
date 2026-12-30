import 'package:flutter/material.dart';
import 'package:go_router/go_router.dart';

import '../../core/models/account_models.dart';
import '../../core/session/session_controller.dart';
import '../../core/widgets/admin_page.dart';
import '../../core/widgets/theme_mode_button.dart';
import 'admin_menu.dart';

/// Cài đặt hệ thống: thông tin tài khoản, giao diện và lối vào các trang cấu hình mà vai trò hiện tại mở được.
class SystemSettingsPage extends StatelessWidget {
  const SystemSettingsPage({super.key, required this.session});

  final SessionController session;

  static const _configPaths = [
    '/settings/security',
    '/settings/privacy',
    '/brand-settings',
    '/branches',
    '/staff',
    '/alerts/channels',
    '/pos-integrations',
    '/api-keys',
    '/billing/subscription',
  ];

  @override
  Widget build(BuildContext context) {
    final role = session.membership?.role;
    final items = [
      for (final path in _configPaths)
        if (roleCanOpen(role, path)) ?menuItemFor(path),
    ];
    return AdminPage(
      title: 'Cài đặt hệ thống',
      subtitle: 'Tài khoản, giao diện và các trang cấu hình của cơ sở.',
      children: [
        Card(
          child: Column(
            children: [
              ListTile(
                leading: const Icon(Icons.person_outline),
                title: Text(session.me?.email ?? ''),
                subtitle: Text([
                  if (role != null) roleLabel(role, branchCount: session.branches.length),
                  ?session.business?.displayName,
                ].join(' · ')),
                trailing: TextButton(onPressed: session.signOut, child: const Text('Đăng xuất')),
              ),
              const Divider(height: 1),
              const ListTile(
                leading: Icon(Icons.palette_outlined),
                title: Text('Giao diện sáng / tối'),
                trailing: ThemeModeButton(),
              ),
            ],
          ),
        ),
        const SizedBox(height: AppSpace.lg),
        Card(
          child: Column(
            children: [
              for (final item in items)
                ListTile(
                  leading: Icon(item.icon),
                  title: Text(item.label),
                  trailing: const Icon(Icons.chevron_right),
                  onTap: () => context.go(item.path),
                ),
            ],
          ),
        ),
      ],
    );
  }
}
