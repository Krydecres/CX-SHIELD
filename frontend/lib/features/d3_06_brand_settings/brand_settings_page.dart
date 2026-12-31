import 'dart:typed_data';

import 'package:flutter/material.dart';
import 'package:image_picker/image_picker.dart';
import 'package:supabase_flutter/supabase_flutter.dart';

import '../../core/api/api_client.dart';
import '../../core/session/session_controller.dart';
import '../../core/theme/app_colors.dart';
import '../../core/widgets/admin_page.dart';
import '../../core/widgets/form_label.dart';
import '../../core/widgets/notice_banner.dart';
import '../d3_02_onboarding/onboarding_validators.dart';
import 'brand_settings_api.dart';
import 'brand_settings_models.dart';

const _presetColors = <String>[
  '#1E40AF',
  '#0F766E',
  '#B45309',
  '#BE123C',
  '#6D28D9',
  '#1D4ED8',
  '#15803D',
  '#111827',
];

final _hexColorRegex = RegExp(r'^#[0-9A-Fa-f]{6}$');

class BrandSettingsPage extends StatefulWidget {
  const BrandSettingsPage({super.key, required this.session, this.api});

  final SessionController session;
  final BrandSettingsApi? api;

  @override
  State<BrandSettingsPage> createState() => _BrandSettingsPageState();
}

class _BrandSettingsPageState extends State<BrandSettingsPage> {
  late final BrandSettingsApi _api = widget.api ?? BrandSettingsApi(widget.session.api);
  final _formKey = GlobalKey<FormState>();
  final _colorController = TextEditingController(text: '#1E40AF');
  final _thankYouController = TextEditingController();

  bool _loading = true;
  bool _saving = false;
  String? _error;
  String? _success;

  String? _currentLogoUrl;
  Uint8List? _pickedLogoBytes;
  String? _pickedLogoExt;
  String? _logoError;

  @override
  void initState() {
    super.initState();
    _load();
  }

  @override
  void dispose() {
    _colorController.dispose();
    _thankYouController.dispose();
    super.dispose();
  }

  Future<void> _load() async {
    final businessId = widget.session.business?.id;
    if (businessId == null) {
      setState(() {
        _loading = false;
        _error = 'Không tìm thấy thông tin cơ sở kinh doanh.';
      });
      return;
    }
    setState(() {
      _loading = true;
      _error = null;
    });
    try {
      final BrandSettingsModel data = await _api.getBrandSettings(businessId);
      if (!mounted) return;
      setState(() {
        _currentLogoUrl = data.logoUrl;
        _colorController.text = data.primaryColor;
        _thankYouController.text = data.thankYouMessage ?? '';
        _pickedLogoBytes = null;
        _pickedLogoExt = null;
        _logoError = null;
        _loading = false;
      });
    } on ApiException catch (e) {
      if (!mounted) return;
      setState(() {
        _loading = false;
        _error = e.message;
      });
    } catch (_) {
      if (!mounted) return;
      setState(() {
        _loading = false;
        _error = 'Không tải được cấu hình thương hiệu.';
      });
    }
  }

  Future<void> _pickLogo() async {
    final file = await ImagePicker().pickImage(source: ImageSource.gallery);
    if (file == null) return;
    final contentType = logoContentType(file.name);
    if (contentType == null) {
      setState(() => _logoError = 'Chỉ hỗ trợ ảnh PNG, JPG hoặc WEBP.');
      return;
    }
    final bytes = await file.readAsBytes();
    if (bytes.length > maxLogoBytes) {
      setState(() => _logoError = 'Logo tối đa 2 MB.');
      return;
    }
    final ext = file.name.split('.').last.toLowerCase();
    setState(() {
      _pickedLogoBytes = bytes;
      _pickedLogoExt = ext == 'jpeg' ? 'jpg' : ext;
      _logoError = null;
    });
  }

  Future<void> _save() async {
    if (!_formKey.currentState!.validate()) return;
    final businessId = widget.session.business?.id;
    if (businessId == null) return;

    setState(() {
      _saving = true;
      _error = null;
      _success = null;
    });

    try {
      String? logoUrl = _currentLogoUrl;
      if (_pickedLogoBytes != null && _pickedLogoExt != null) {
        logoUrl = await _api.uploadLogo(
          bytes: _pickedLogoBytes!,
          extension: _pickedLogoExt!,
          contentType: logoContentTypes[_pickedLogoExt!]!,
        );
      }
      final updated = await _api.updateBrandSettings(
        businessId: businessId,
        logoUrl: logoUrl,
        primaryColor: _colorController.text.trim().toUpperCase(),
        thankYouMessage: _thankYouController.text.trim().isEmpty ? null : _thankYouController.text.trim(),
      );
      if (!mounted) return;
      setState(() {
        _currentLogoUrl = updated.logoUrl;
        _colorController.text = updated.primaryColor;
        _thankYouController.text = updated.thankYouMessage ?? '';
        _pickedLogoBytes = null;
        _pickedLogoExt = null;
        _saving = false;
        _success = 'Đã lưu cấu hình thương hiệu thành công.';
      });
    } on StorageException catch (e) {
      if (!mounted) return;
      setState(() {
        _saving = false;
        _error = 'Không tải được logo lên: ${e.message}';
      });
    } on ApiException catch (e) {
      if (!mounted) return;
      setState(() {
        _saving = false;
        _error = e.message;
      });
    } catch (_) {
      if (!mounted) return;
      setState(() {
        _saving = false;
        _error = 'Không lưu được cấu hình thương hiệu.';
      });
    }
  }

  Color _parseColor(String hex) {
    final clean = hex.trim().replaceFirst('#', '');
    if (clean.length == 6) {
      final val = int.tryParse(clean, radix: 16);
      if (val != null) return Color(0xFF000000 | val);
    }
    return const Color(0xFF1E40AF);
  }

  @override
  Widget build(BuildContext context) {
    return AdminPage(
      title: 'Tùy biến thương hiệu trang khảo sát',
      subtitle: 'Cấu hình logo, màu thương hiệu và thông điệp cảm ơn hiển thị trên trang khảo sát.',
      children: [
        if (_loading)
          const Center(child: Padding(padding: EdgeInsets.all(32), child: CircularProgressIndicator()))
        else
          Form(
            key: _formKey,
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                if (_error != null) ...[
                  NoticeBanner(message: _error!, type: NoticeType.error),
                  const SizedBox(height: 16),
                ],
                if (_success != null) ...[
                  NoticeBanner(message: _success!, type: NoticeType.success),
                  const SizedBox(height: 16),
                ],
                  Card(
                    child: Padding(
                      padding: const EdgeInsets.all(20),
                      child: Column(
                        crossAxisAlignment: CrossAxisAlignment.start,
                        children: [
                          const FormLabel('Logo thương hiệu'),
                          const SizedBox(height: 8),
                          _buildLogoPicker(),
                          const SizedBox(height: 20),
                          const FormLabel('Màu thương hiệu (#RRGGBB)'),
                          const SizedBox(height: 8),
                          _buildColorPicker(),
                          const SizedBox(height: 20),
                          const FormLabel('Thông điệp cảm ơn'),
                          const SizedBox(height: 8),
                          TextFormField(
                            controller: _thankYouController,
                            maxLines: 3,
                            maxLength: 500,
                            decoration: const InputDecoration(
                              hintText: 'Ví dụ: Cảm ơn bạn đã ghé thăm và góp ý cho chúng tôi!',
                              border: OutlineInputBorder(),
                            ),
                          ),
                          const SizedBox(height: 20),
                          Align(
                            alignment: Alignment.centerRight,
                            child: FilledButton.icon(
                              onPressed: _saving ? null : _save,
                              icon: _saving
                                  ? const SizedBox(
                                      width: 16,
                                      height: 16,
                                      child: CircularProgressIndicator(strokeWidth: 2, color: Colors.white),
                                    )
                                  : const Icon(Icons.save_outlined),
                              label: Text(_saving ? 'Đang lưu...' : 'Lưu cấu hình'),
                            ),
                          ),
                        ],
                      ),
                    ),
                  ),
                ],
              ),
            ),
      ],
    );
  }

  Widget _buildLogoPicker() {
    final hasPreview = _pickedLogoBytes != null || (_currentLogoUrl != null && _currentLogoUrl!.isNotEmpty);
    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Row(
          children: [
            InkWell(
              onTap: _saving ? null : _pickLogo,
              borderRadius: BorderRadius.circular(12),
              child: Container(
                width: 96,
                height: 96,
                decoration: BoxDecoration(
                  borderRadius: BorderRadius.circular(12),
                  border: Border.all(color: _logoError != null ? context.colors.error : context.colors.border),
                  color: context.colors.surface,
                ),
                clipBehavior: Clip.antiAlias,
                child: _pickedLogoBytes != null
                    ? Image.memory(_pickedLogoBytes!, fit: BoxFit.contain)
                    : (_currentLogoUrl != null && _currentLogoUrl!.isNotEmpty)
                        ? Image.network(
                            _currentLogoUrl!,
                            fit: BoxFit.contain,
                            errorBuilder: (_, _, _) => const Icon(Icons.broken_image_outlined, size: 32),
                          )
                        : Icon(Icons.add_photo_alternate_outlined, size: 32, color: context.colors.textSecondary),
              ),
            ),
            const SizedBox(width: 16),
            Expanded(
              child: Column(
                crossAxisAlignment: CrossAxisAlignment.start,
                children: [
                  OutlinedButton.icon(
                    onPressed: _saving ? null : _pickLogo,
                    icon: const Icon(Icons.upload_outlined, size: 18),
                    label: Text(hasPreview ? 'Thay đổi logo' : 'Tải logo lên'),
                  ),
                  if (hasPreview)
                    TextButton(
                      onPressed: _saving
                          ? null
                          : () => setState(() {
                                _pickedLogoBytes = null;
                                _pickedLogoExt = null;
                                _currentLogoUrl = null;
                              }),
                      child: const Text('Xoá logo'),
                    ),
                  Text(
                    'PNG, JPG hoặc WEBP. Tối đa 2 MB.',
                    style: TextStyle(fontSize: 12, color: context.colors.textSecondary),
                  ),
                ],
              ),
            ),
          ],
        ),
        if (_logoError != null) ...[
          const SizedBox(height: 6),
          Text(_logoError!, style: TextStyle(color: context.colors.error, fontSize: 12)),
        ],
      ],
    );
  }

  Widget _buildColorPicker() {
    final currentColor = _parseColor(_colorController.text);
    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Wrap(
          spacing: 10,
          runSpacing: 10,
          children: _presetColors.map((hex) {
            final selected = _colorController.text.trim().toUpperCase() == hex;
            return InkWell(
              onTap: _saving ? null : () => setState(() => _colorController.text = hex),
              borderRadius: BorderRadius.circular(20),
              child: Container(
                width: 34,
                height: 34,
                decoration: BoxDecoration(
                  color: _parseColor(hex),
                  shape: BoxShape.circle,
                  border: Border.all(
                    color: selected ? Colors.black : Colors.transparent,
                    width: 2.5,
                  ),
                ),
                child: selected ? const Icon(Icons.check, color: Colors.white, size: 18) : null,
              ),
            );
          }).toList(),
        ),
        const SizedBox(height: 12),
        Row(
          children: [
            Container(
              width: 38,
              height: 38,
              decoration: BoxDecoration(
                color: currentColor,
                borderRadius: BorderRadius.circular(8),
                border: Border.all(color: context.colors.border),
              ),
            ),
            const SizedBox(width: 12),
            SizedBox(
              width: 160,
              child: TextFormField(
                controller: _colorController,
                onChanged: (_) => setState(() {}),
                decoration: const InputDecoration(
                  hintText: '#1E40AF',
                  border: OutlineInputBorder(),
                  isDense: true,
                ),
                validator: (val) {
                  if (val == null || val.trim().isEmpty) {
                    return 'Vui lòng nhập mã màu';
                  }
                  if (!_hexColorRegex.hasMatch(val.trim())) {
                    return 'Mã màu phải có dạng #RRGGBB';
                  }
                  return null;
                },
              ),
            ),
          ],
        ),
      ],
    );
  }
}
