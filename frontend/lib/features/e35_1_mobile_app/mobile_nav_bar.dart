import 'package:flutter/material.dart';

import '../../core/theme/app_colors.dart';

/// Một mục trên thanh điều hướng dưới của bản di động (M6-02).
class MobileNavItem {
  const MobileNavItem({required this.label, required this.icon, this.path});

  final String label;
  final IconData icon;

  /// null = mục "Thêm": mở ngăn kéo menu đầy đủ thay vì điều hướng.
  final String? path;
}

const mobileNavItems = [
  MobileNavItem(label: 'Hôm nay', icon: Icons.today_outlined, path: '/today'),
  MobileNavItem(label: 'Khiếu nại', icon: Icons.support_agent_outlined, path: '/complaints'),
  MobileNavItem(label: 'Đánh giá', icon: Icons.star_outline, path: '/reviews'),
  MobileNavItem(label: 'Thêm', icon: Icons.menu),
];

/// Chỉ số tab đang mở theo đường dẫn hiện tại; -1 khi màn hiện tại không thuộc thanh dưới.
int mobileNavIndexFor(String location) {
  for (var index = 0; index < mobileNavItems.length; index++) {
    final path = mobileNavItems[index].path;
    if (path == null) continue;
    if (location == path || location.startsWith('$path/') || location.startsWith('$path?')) {
      return index;
    }
  }
  return -1;
}

/// Thanh điều hướng dưới cho điện thoại: bốn lối tắt chính của E35.1.
class MobileNavBar extends StatelessWidget {
  const MobileNavBar({
    super.key,
    required this.location,
    required this.onSelect,
    this.hiddenPaths = const {},
  });

  final String location;
  final ValueChanged<String> onSelect;

  /// D6-12: mục bị tắt bởi cờ tính năng (ví dụ /reviews khi hộp thư Google đang tắt).
  final Set<String> hiddenPaths;

  @override
  Widget build(BuildContext context) {
    final colors = context.colors;
    final selectedIndex = mobileNavIndexFor(location);
    final scaffold = Scaffold.maybeOf(context);
    return Container(
      decoration: BoxDecoration(
        color: colors.surface,
        border: Border(top: BorderSide(color: colors.border)),
      ),
      child: SafeArea(
        top: false,
        child: SizedBox(
          height: 60,
          child: Row(
            children: [
              for (var index = 0; index < mobileNavItems.length; index++)
                if (!(mobileNavItems[index].path != null &&
                    hiddenPaths.contains(mobileNavItems[index].path)))
                Expanded(
                  child: _MobileNavButton(
                    item: mobileNavItems[index],
                    selected: index == selectedIndex,
                    onTap: () {
                      final path = mobileNavItems[index].path;
                      if (path == null) {
                        scaffold?.openDrawer();
                      } else {
                        onSelect(path);
                      }
                    },
                  ),
                ),
            ],
          ),
        ),
      ),
    );
  }
}

class _MobileNavButton extends StatelessWidget {
  const _MobileNavButton({
    required this.item,
    required this.selected,
    required this.onTap,
  });

  final MobileNavItem item;
  final bool selected;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final colors = context.colors;
    final foreground = selected ? colors.accent : colors.textMuted;
    return Semantics(
      selected: selected,
      button: true,
      label: item.label,
      child: InkWell(
        onTap: onTap,
        child: Column(
          mainAxisAlignment: MainAxisAlignment.center,
          children: [
            Icon(item.icon, size: 24, color: foreground),
            const SizedBox(height: 3),
            Text(
              item.label,
              maxLines: 1,
              overflow: TextOverflow.ellipsis,
              style: TextStyle(
                color: foreground,
                fontSize: 11,
                fontWeight: selected ? FontWeight.w600 : FontWeight.w500,
              ),
            ),
          ],
        ),
      ),
    );
  }
}
