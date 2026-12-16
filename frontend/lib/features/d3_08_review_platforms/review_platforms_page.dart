import 'package:flutter/material.dart';
import 'package:flutter/services.dart';

import '../../core/session/session_controller.dart';
import 'review_platforms_api.dart';
import 'review_platforms_models.dart';

class ReviewPlatformsPage extends StatefulWidget {
  const ReviewPlatformsPage({super.key, required this.session});

  final SessionController session;

  @override
  State<ReviewPlatformsPage> createState() => _ReviewPlatformsPageState();
}

class _ReviewPlatformsPageState extends State<ReviewPlatformsPage> {
  bool _loading = true;
  bool _saving = false;
  String? _error;
  String? _success;
  String? _branchId;

  final Map<String, bool> _activeMap = {};
  final Map<String, TextEditingController> _urlControllers = {};
  final Map<String, TextEditingController> _weightControllers = {};
  final Map<String, ReviewPlatformItem> _existingItems = {};

  @override
  void initState() {
    super.initState();
    for (final name in supportedReviewPlatforms) {
      _activeMap[name] = name == 'Google Maps';
      _urlControllers[name] = TextEditingController();
      _weightControllers[name] = TextEditingController(text: name == 'Google Maps' ? '100' : '0');
    }
    widget.session.addListener(_onSessionChanged);
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (mounted) _onSessionChanged();
    });
  }

  @override
  void dispose() {
    widget.session.removeListener(_onSessionChanged);
    for (final c in _urlControllers.values) {
      c.dispose();
    }
    for (final c in _weightControllers.values) {
      c.dispose();
    }
    super.dispose();
  }

  void _onSessionChanged() {
    final branches = widget.session.branches;
    final nextBranchId =
        widget.session.selectedBranch?.id ?? (branches.isNotEmpty ? branches.first.id : null);
    if (nextBranchId == null) {
      setState(() {
        _loading = false;
        _error = 'Chưa có chi nhánh nào được cấu hình.';
      });
      return;
    }
    if (nextBranchId != _branchId || (_existingItems.isEmpty && _loading)) {
      _branchId = nextBranchId;
      _loadData();
    }
  }

  Future<void> _loadData() async {
    final branchId = _branchId;
    if (branchId == null) {
      setState(() {
        _loading = false;
        _error = 'Chưa có chi nhánh nào được cấu hình.';
      });
      return;
    }

    setState(() {
      _loading = true;
      _error = null;
      _success = null;
    });

    try {
      final api = ReviewPlatformsApi(widget.session.api);
      final items = await api.load(branchId);
      if (!mounted || branchId != _branchId) return;

      setState(() {
        _existingItems.clear();
        for (final name in supportedReviewPlatforms) {
          _activeMap[name] = false;
          _urlControllers[name]!.text = '';
          _weightControllers[name]!.text = '0';
        }
        for (final item in items) {
          final key = _matchSupportedName(item.platformName);
          if (key != null) {
            _existingItems[key] = item;
            _activeMap[key] = item.isActive;
            _urlControllers[key]!.text = item.reviewDirectUrl ?? '';
            _weightControllers[key]!.text = item.routingWeightPercent.toStringAsFixed(0);
          }
        }
        if (items.isEmpty) {
          _activeMap['Google Maps'] = true;
          _weightControllers['Google Maps']!.text = '100';
        }
        _loading = false;
      });
    } catch (e) {
      if (!mounted) return;
      setState(() {
        _loading = false;
        _error = 'Không thể tải cấu hình kênh đánh giá: $e';
      });
    }
  }

  String? _matchSupportedName(String name) {
    if (name.toUpperCase() == 'GOOGLE') return 'Google Maps';
    for (final supported in supportedReviewPlatforms) {
      if (supported.toLowerCase() == name.toLowerCase()) {
        return supported;
      }
    }
    return null;
  }

  double _totalActiveWeight() {
    double sum = 0;
    for (final name in supportedReviewPlatforms) {
      if (_activeMap[name] == true) {
        sum += double.tryParse(_weightControllers[name]?.text.trim() ?? '0') ?? 0;
      }
    }
    return sum;
  }

  Future<void> _save() async {
    final branchId = _branchId;
    if (branchId == null) return;

    final total = _totalActiveWeight();
    final hasActive = _activeMap.values.any((v) => v);
    if (hasActive && (total - 100.0).abs() > 0.01) {
      setState(() {
        _error = 'Tổng tỷ lệ điều hướng của các kênh đang bật phải bằng 100% (hiện tại: ${total.toStringAsFixed(0)}%).';
        _success = null;
      });
      return;
    }

    final payload = <ReviewPlatformItem>[];
    for (final name in supportedReviewPlatforms) {
      final isActive = _activeMap[name] == true;
      final url = _urlControllers[name]!.text.trim();
      final weight = double.tryParse(_weightControllers[name]!.text.trim()) ?? 0;
      final existing = _existingItems[name];

      if (isActive && !_isValidHttpUrl(url)) {
        setState(() {
          _error = 'Kênh "$name" đang bật phải có URL đánh giá hợp lệ (bắt đầu bằng http:// hoặc https:// và có tên miền).';
          _success = null;
        });
        return;
      }

      if (existing != null || isActive || url.isNotEmpty) {
        payload.add(ReviewPlatformItem(
          id: existing?.id,
          platformName: name,
          googlePlaceId: existing?.googlePlaceId,
          reviewDirectUrl: url,
          placeName: existing?.placeName,
          placeAddress: existing?.placeAddress,
          routingWeightPercent: weight,
          isActive: isActive,
        ));
      }
    }

    setState(() {
      _saving = true;
      _error = null;
      _success = null;
    });

    try {
      final api = ReviewPlatformsApi(widget.session.api);
      final saved = await api.save(branchId, payload);
      if (!mounted) return;
      setState(() {
        _saving = false;
        _success = 'Đã lưu cấu hình kênh đánh giá đa nền tảng.';
        for (final item in saved) {
          final key = _matchSupportedName(item.platformName);
          if (key != null) {
            _existingItems[key] = item;
          }
        }
      });
    } catch (e) {
      if (!mounted) return;
      setState(() {
        _saving = false;
        _error = 'Lưu cấu hình thất bại: $e';
      });
    }
  }

  @override
  Widget build(BuildContext context) {
    final totalWeight = _totalActiveWeight();
    final isWeightValid = !_activeMap.values.any((v) => v) || (totalWeight - 100.0).abs() <= 0.01;

    return Scaffold(
      body: _loading
          ? const Center(child: CircularProgressIndicator())
          : SingleChildScrollView(
              padding: const EdgeInsets.all(24),
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  Text('Kênh đánh giá đa nền tảng (D3-08)', style: Theme.of(context).textTheme.headlineSmall),
                  const SizedBox(height: 4),
                  Text(
                    'Chi nhánh đang cấu hình: ${widget.session.selectedBranch?.name ?? 'Mặc định'} · '
                    'Cấu hình các kênh điều hướng khách hàng đánh giá 4–5 sao và tỷ lệ phân bổ.',
                  ),
                  const SizedBox(height: 16),
                  if (_error != null)
                    Card(
                      color: Colors.red.shade50,
                      child: Padding(
                        padding: const EdgeInsets.all(12),
                        child: Text(_error!, style: TextStyle(color: Colors.red.shade800)),
                      ),
                    ),
                  if (_success != null)
                    Card(
                      color: Colors.green.shade50,
                      child: Padding(
                        padding: const EdgeInsets.all(12),
                        child: Text(_success!, style: TextStyle(color: Colors.green.shade800)),
                      ),
                    ),
                  const SizedBox(height: 12),
                  ...supportedReviewPlatforms.map((name) {
                    final active = _activeMap[name] == true;
                    return Card(
                      margin: const EdgeInsets.only(bottom: 12),
                      child: Padding(
                        padding: const EdgeInsets.all(16),
                        child: Column(
                          crossAxisAlignment: CrossAxisAlignment.start,
                          children: [
                            Row(
                              children: [
                                Expanded(
                                  child: Text(name, style: Theme.of(context).textTheme.titleMedium),
                                ),
                                Switch(
                                  value: active,
                                  onChanged: (val) => setState(() => _activeMap[name] = val),
                                ),
                              ],
                            ),
                            const SizedBox(height: 8),
                            Row(
                              children: [
                                Expanded(
                                  flex: 3,
                                  child: TextField(
                                    controller: _urlControllers[name],
                                    enabled: active,
                                    decoration: InputDecoration(
                                      labelText: 'Đường dẫn đánh giá trực tiếp ($name)',
                                      hintText: 'https://...',
                                      border: const OutlineInputBorder(),
                                    ),
                                  ),
                                ),
                                const SizedBox(width: 12),
                                Expanded(
                                  flex: 1,
                                  child: TextField(
                                    controller: _weightControllers[name],
                                    enabled: active,
                                    keyboardType: TextInputType.number,
                                    inputFormatters: [FilteringTextInputFormatter.digitsOnly],
                                    onChanged: (_) => setState(() {}),
                                    decoration: const InputDecoration(
                                      labelText: 'Tỷ lệ (%)',
                                      border: OutlineInputBorder(),
                                    ),
                                  ),
                                ),
                              ],
                            ),
                          ],
                        ),
                      ),
                    );
                  }),
                  const SizedBox(height: 8),
                  Row(
                    mainAxisAlignment: MainAxisAlignment.spaceBetween,
                    children: [
                      Text(
                        'Tổng tỷ lệ đang bật: ${totalWeight.toStringAsFixed(0)}% / 100%',
                        style: TextStyle(
                          fontWeight: FontWeight.bold,
                          color: isWeightValid ? Colors.green.shade700 : Colors.red.shade700,
                        ),
                      ),
                      FilledButton.icon(
                        onPressed: _saving ? null : _save,
                        icon: _saving
                            ? const SizedBox(width: 16, height: 16, child: CircularProgressIndicator(strokeWidth: 2))
                            : const Icon(Icons.save),
                        label: const Text('Lưu cấu hình'),
                      ),
                    ],
                  ),
                ],
              ),
            ),
    );
  }

  static bool _isValidHttpUrl(String raw) {
    final uri = Uri.tryParse(raw.trim());
    return uri != null &&
        (uri.scheme == 'http' || uri.scheme == 'https') &&
        uri.host.trim().isNotEmpty;
  }
}
