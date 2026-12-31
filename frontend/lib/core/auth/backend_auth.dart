import 'dart:async';
import 'dart:convert';

import 'package:flutter/foundation.dart';
import 'package:http/http.dart' as http;
import 'package:shared_preferences/shared_preferences.dart';

import '../api/api_client.dart';
import '../config/app_config.dart';

/// Phiên đăng nhập email/mật khẩu do backend Spring Boot cấp (JWT tự ký, kiểm tra mật khẩu bằng JDBC).
///
/// Đăng nhập Google vẫn đi qua Supabase Auth; [ApiClient] ưu tiên token của lớp này khi có.
class BackendAuth extends ChangeNotifier {
  BackendAuth({http.Client? httpClient, String? baseUrl})
      : _http = httpClient ?? http.Client(),
        _baseUrl = baseUrl ?? AppConfig.apiBaseUrl;

  /// Dùng chung cho cả app; test có thể tạo bản riêng.
  static final BackendAuth instance = BackendAuth();

  static const _storageKey = 'cxshield.backend_auth';

  /// Làm mới access token khi còn dưới khoảng này.
  static const _refreshMargin = Duration(seconds: 60);

  final http.Client _http;
  final String _baseUrl;

  String? _accessToken;
  String? _refreshToken;
  DateTime? _expiresAt;
  Future<void>? _refreshing;

  bool get signedIn => _accessToken != null;

  /// Token hiện tại, không tự làm mới.
  String? get accessToken => _accessToken;

  /// Đọc phiên đã lưu từ lần mở app trước.
  Future<void> restore() async {
    final prefs = await SharedPreferences.getInstance();
    final raw = prefs.getString(_storageKey);
    if (raw == null) return;
    try {
      final json = jsonDecode(raw) as Map<String, dynamic>;
      _accessToken = json['accessToken'] as String?;
      _refreshToken = json['refreshToken'] as String?;
      final expires = json['expiresAt'] as String?;
      _expiresAt = expires == null ? null : DateTime.tryParse(expires);
      notifyListeners();
    } catch (_) {
      await prefs.remove(_storageKey);
    }
  }

  Future<void> login(String email, String password) async {
    final json = await _post('/public/auth/login', {'email': email, 'password': password});
    await _apply(json);
  }

  Future<void> loginWithGoogle({String? idToken, String? accessToken}) async {
    final json = await _post('/auth/google', {
      if (idToken != null && idToken.isNotEmpty) 'idToken': idToken,
      if (accessToken != null && accessToken.isNotEmpty) 'accessToken': accessToken,
    });
    await _apply(json);
  }

  /// Đăng ký tài khoản mới; backend tạo tài khoản và đăng nhập luôn.
  Future<void> register(String email, String password, {String? fullName}) async {
    final json = await _post('/public/auth/register', {
      'email': email,
      'password': password,
      if (fullName != null && fullName.isNotEmpty) 'fullName': fullName,
    });
    await _apply(json);
  }

  /// Lấy khoá và mã QR để bật xác thực hai lớp cho phiên này.
  Future<({String secret, String uri})> enrollMfa() async {
    final json = await _post('/auth/mfa/enroll', const {}, token: await validAccessToken());
    return (secret: json['secret'] as String, uri: json['uri'] as String);
  }

  /// Xác thực mã 6 số hoặc mã dự phòng; backend trả token mới đã qua bước 2FA.
  Future<void> verifyMfa({String? code, String? recoveryCode}) async {
    final json = await _post(
      '/auth/mfa/verify',
      {'code': ?code, 'recoveryCode': ?recoveryCode},
      token: await validAccessToken(),
    );
    await _apply(json);
  }

  /// Phiên đã qua bước xác thực hai lớp (claim `aal` trong token).
  bool get mfaVerified {
    final parts = _accessToken?.split('.');
    if (parts == null || parts.length != 3) return false;
    try {
      final payload = jsonDecode(utf8.decode(base64Url.decode(base64Url.normalize(parts[1])))) as Map<String, dynamic>;
      return payload['aal'] == 'aal2';
    } catch (_) {
      return false;
    }
  }

  /// Access token còn hiệu lực, tự làm mới khi sắp hết hạn. Trả null nếu không có phiên backend.
  Future<String?> validAccessToken() async {
    if (_accessToken == null) return null;
    final expires = _expiresAt;
    if (expires != null && DateTime.now().toUtc().add(_refreshMargin).isAfter(expires)) {
      await (_refreshing ??= _refresh().whenComplete(() => _refreshing = null));
    }
    return _accessToken;
  }

  /// Đăng xuất: báo backend thu hồi phiên (lỗi mạng bỏ qua) rồi xoá token đã lưu.
  Future<void> signOut() async {
    final token = _accessToken;
    if (token == null) return;
    try {
      await _http.post(Uri.parse('$_baseUrl/api/v1/auth/logout'), headers: {'Authorization': 'Bearer $token'});
    } catch (_) {
      // Không chặn đăng xuất trên máy khi mạng lỗi.
    }
    await _clear();
  }

  Future<void> _refresh() async {
    final refresh = _refreshToken;
    if (refresh == null) {
      await _clear();
      return;
    }
    try {
      final json = await _post('/public/auth/refresh', {'refreshToken': refresh});
      await _apply(json);
    } on ApiException catch (e) {
      // Refresh token hết hạn hoặc phiên đã bị thu hồi: buộc đăng nhập lại.
      if (e.statusCode == 401) await _clear();
      rethrow;
    }
  }

  Future<void> _apply(Map<String, dynamic> json) async {
    _accessToken = json['accessToken'] as String?;
    _refreshToken = json['refreshToken'] as String?;
    final expires = json['expiresAt'] as String?;
    _expiresAt = expires == null ? null : DateTime.tryParse(expires);
    final prefs = await SharedPreferences.getInstance();
    await prefs.setString(
      _storageKey,
      jsonEncode({'accessToken': _accessToken, 'refreshToken': _refreshToken, 'expiresAt': expires}),
    );
    notifyListeners();
  }

  Future<void> _clear() async {
    final hadSession = _accessToken != null;
    _accessToken = null;
    _refreshToken = null;
    _expiresAt = null;
    final prefs = await SharedPreferences.getInstance();
    await prefs.remove(_storageKey);
    if (hadSession) notifyListeners();
  }

  Future<Map<String, dynamic>> _post(String path, Map<String, dynamic> body, {String? token}) async {
    final http.Response response;
    try {
      response = await _http.post(
        Uri.parse('$_baseUrl/api/v1$path'),
        headers: {
          'Content-Type': 'application/json',
          'Accept': 'application/json',
          if (token != null) 'Authorization': 'Bearer $token',
        },
        body: jsonEncode(body),
      );
    } catch (_) {
      throw ApiException(
        statusCode: 0,
        code: 'NETWORK_ERROR',
        message: 'Không kết nối được máy chủ. Vui lòng kiểm tra mạng và thử lại.',
      );
    }
    final text = utf8.decode(response.bodyBytes);
    final decoded = text.isEmpty ? null : jsonDecode(text);
    if (response.statusCode >= 200 && response.statusCode < 300 && decoded is Map<String, dynamic>) {
      return decoded;
    }
    if (decoded is Map<String, dynamic>) {
      throw ApiException(
        statusCode: response.statusCode,
        code: decoded['code'] as String? ?? 'ERROR',
        message: decoded['message'] as String? ?? 'Đã có lỗi xảy ra.',
        fieldErrors: (decoded['fieldErrors'] as Map<String, dynamic>? ?? const {})
            .map((key, value) => MapEntry(key, value.toString())),
      );
    }
    throw ApiException(
      statusCode: response.statusCode,
      code: 'ERROR',
      message: 'Đã có lỗi xảy ra (HTTP ${response.statusCode}).',
    );
  }
}
