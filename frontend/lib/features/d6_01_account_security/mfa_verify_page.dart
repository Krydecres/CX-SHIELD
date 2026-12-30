import 'package:flutter/material.dart';
import 'package:supabase_flutter/supabase_flutter.dart';

import '../../core/session/session_controller.dart';
import '../../core/theme/app_colors.dart';
import '../../core/widgets/form_label.dart';
import '../../core/widgets/notice_banner.dart';
import '../../core/widgets/theme_mode_button.dart';
import '../d3_01_auth/auth_error_messages.dart';
import 'security_api.dart';

/// Màn hình xác thực 2FA khi đăng nhập (SEQ-06 · E32.1).
class MfaVerifyPage extends StatefulWidget {
  const MfaVerifyPage({super.key, required this.session, this.securityApi, this.auth});

  final SessionController session;
  final SecurityApi? securityApi;
  final GoTrueClient? auth;

  @override
  State<MfaVerifyPage> createState() => _MfaVerifyPageState();
}

class _MfaVerifyPageState extends State<MfaVerifyPage> {
  final _codeController = TextEditingController();
  bool _useRecoveryCode = false;
  bool _busy = false;
  String? _error;

  GoTrueClient get _auth => widget.auth ?? Supabase.instance.client.auth;
  SecurityApi get _api => widget.securityApi ?? SecurityApi(widget.session.api);

  @override
  void dispose() {
    _codeController.dispose();
    super.dispose();
  }

  Future<void> _submit() async {
    final code = _codeController.text.trim();
    if (code.isEmpty) {
      setState(() => _error = _useRecoveryCode ? 'Vui lòng nhập mã dự phòng.' : 'Vui lòng nhập mã OTP 6 số.');
      return;
    }
    setState(() {
      _busy = true;
      _error = null;
    });
    try {
      final session = widget.session;
      if (session.backendSession) {
        await session.backendAuth.verifyMfa(
          code: _useRecoveryCode ? null : code,
          recoveryCode: _useRecoveryCode ? code : null,
        );
        await session.completeMfaVerification();
        return;
      }
      if (_useRecoveryCode) {
        await _api.verifyRecoveryCode(code);
        await widget.session.completeMfaVerification(recoveryCode: true);
        return;
      }
      final factors = await _auth.mfa.listFactors();
      if (factors.totp.isEmpty) {
        await widget.session.completeMfaVerification();
        return;
      }
      await _auth.mfa.challengeAndVerify(factorId: factors.totp.first.id, code: code);
      await widget.session.completeMfaVerification();
    } catch (e) {
      if (mounted) {
        setState(() => _error = e is AuthException ? authErrorMessage(e) : e.toString());
      }
    } finally {
      if (mounted) setState(() => _busy = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    return Scaffold(
      floatingActionButtonLocation: FloatingActionButtonLocation.endTop,
      floatingActionButton: const Padding(padding: EdgeInsets.only(top: 4), child: ThemeModeButton()),
      body: Center(
        child: SingleChildScrollView(
          padding: const EdgeInsets.all(24),
          child: ConstrainedBox(
            constraints: const BoxConstraints(maxWidth: 480),
            child: Card(
              child: Padding(
                padding: const EdgeInsets.all(32),
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.stretch,
                  children: [
                    Row(
                      children: [
                        Icon(Icons.verified_user_outlined, color: context.colors.accent),
                        const SizedBox(width: 10),
                        Expanded(
                          child: Text('Xác thực hai lớp (2FA)', style: theme.textTheme.titleLarge),
                        ),
                      ],
                    ),
                    const SizedBox(height: 8),
                    Text(
                      _useRecoveryCode
                          ? 'Nhập một mã dự phòng bạn đã lưu (mỗi mã chỉ dùng một lần).'
                          : 'Nhập mã 6 số từ ứng dụng Google Authenticator hoặc Microsoft Authenticator.',
                      style: theme.textTheme.bodyMedium?.copyWith(color: context.colors.textSecondary),
                    ),
                    const SizedBox(height: 20),
                    if (_error != null) ...[
                      NoticeBanner(message: _error!, type: NoticeType.error),
                      const SizedBox(height: 16),
                    ],
                    FormLabel(_useRecoveryCode ? 'Mã dự phòng' : 'Mã OTP 6 số'),
                    TextField(
                      controller: _codeController,
                      enabled: !_busy,
                      keyboardType: _useRecoveryCode ? TextInputType.text : TextInputType.number,
                      maxLength: _useRecoveryCode ? 16 : 6,
                      decoration: InputDecoration(
                        hintText: _useRecoveryCode ? 'XXXX-XXXX' : '123456',
                        counterText: '',
                      ),
                      onSubmitted: (_) => _submit(),
                    ),
                    const SizedBox(height: 20),
                    FilledButton(
                      onPressed: _busy ? null : _submit,
                      child: _busy
                          ? const SizedBox.square(dimension: 18, child: CircularProgressIndicator(strokeWidth: 2))
                          : const Text('Xác thực đăng nhập'),
                    ),
                    const SizedBox(height: 12),
                    Wrap(
                      alignment: WrapAlignment.spaceBetween,
                      children: [
                        TextButton(
                          onPressed: _busy
                              ? null
                              : () => setState(() {
                                    _useRecoveryCode = !_useRecoveryCode;
                                    _error = null;
                                    _codeController.clear();
                                  }),
                          child: Text(_useRecoveryCode ? 'Dùng mã OTP 6 số' : 'Dùng mã dự phòng'),
                        ),
                        TextButton(
                          onPressed: _busy ? null : widget.session.signOut,
                          child: const Text('Đăng xuất'),
                        ),
                      ],
                    ),
                  ],
                ),
              ),
            ),
          ),
        ),
      ),
    );
  }
}
