import 'dart:convert';

import 'package:http/http.dart' as http;
import 'package:supabase_flutter/supabase_flutter.dart';

import '../config/app_config.dart';

/// Lỗi trả về từ backend theo mẫu `{code, message, fieldErrors}`.
class ApiException implements Exception {
  ApiException({required this.statusCode, required this.code, required this.message, this.fieldErrors = const {}});

  final int statusCode;
  final String code;
  final String message;
  final Map<String, String> fieldErrors;

  @override
  String toString() => message;
}

/// Gọi REST API Spring Boot, đính kèm access token Supabase của người đang đăng nhập.
class ApiClient {
  ApiClient({http.Client? httpClient, String? baseUrl, String? Function()? accessToken})
      : _http = httpClient ?? http.Client(),
        _baseUrl = baseUrl ?? AppConfig.apiBaseUrl,
        _accessToken = accessToken ?? _supabaseAccessToken;

  final http.Client _http;
  final String _baseUrl;
  final String? Function() _accessToken;

  static String? _supabaseAccessToken() => Supabase.instance.client.auth.currentSession?.accessToken;

  /// Ghép tiền tố `/api/v1` đúng **một** lần.
  ///
  /// Người gọi chỉ truyền phần sau tiền tố (`/qr-codes`). Nếu lỡ truyền cả
  /// `/api/v1/...` thì phần trùng được bỏ đi, thay vì tạo ra
  /// `/api/v1/api/v1/...` — Spring Boot trả về 404 "No static resource".
  String _url(String path) {
    final suffix = path.startsWith('/api/v1/') ? path.substring('/api/v1'.length) : path;
    return '$_baseUrl/api/v1$suffix';
  }

  Future<dynamic> get(String path) => _send('GET', path);

  Future<dynamic> post(String path, Map<String, dynamic> body) => _send('POST', path, body);

  Future<dynamic> put(String path, Map<String, dynamic> body) => _send('PUT', path, body);

  Future<dynamic> delete(String path) => _send('DELETE', path);

  Future<List<int>> getBytes(String path) async {
    final token = _accessToken();
    final request = http.Request('GET', Uri.parse(_url(path)));
    if (token != null) {
      request.headers['Authorization'] = 'Bearer $token';
    }
    final http.Response response;
    try {
      response = await http.Response.fromStream(await _http.send(request));
    } catch (_) {
      throw ApiException(
        statusCode: 0,
        code: 'NETWORK_ERROR',
        message: 'Không kết nối được máy chủ, vui lòng thử lại.',
      );
    }
    if (response.statusCode >= 200 && response.statusCode < 300) {
      return response.bodyBytes;
    }
    final decoded = jsonDecode(utf8.decode(response.bodyBytes)) as Map<String, dynamic>;
    throw ApiException(
      statusCode: response.statusCode,
      code: decoded['code'] as String? ?? 'API_ERROR',
      message: decoded['message'] as String? ?? 'Đã có lỗi xảy ra.',
    );
  }

  Future<dynamic> _send(String method, String path, [Map<String, dynamic>? body]) async {
    final token = _accessToken();
    final request = http.Request(method, Uri.parse(_url(path)))
      ..headers['Accept'] = 'application/json';
    if (token != null) {
      request.headers['Authorization'] = 'Bearer $token';
    }
    if (body != null) {
      request.headers['Content-Type'] = 'application/json';
      request.body = jsonEncode(body);
    }

    final http.Response response;
    try {
      response = await http.Response.fromStream(await _http.send(request));
    } catch (_) {
      throw ApiException(
        statusCode: 0,
        code: 'NETWORK_ERROR',
        message: 'Không kết nối được máy chủ. Vui lòng kiểm tra mạng và thử lại.',
      );
    }

    final text = utf8.decode(response.bodyBytes);
    final decoded = text.isEmpty ? null : jsonDecode(text);
    if (response.statusCode >= 200 && response.statusCode < 300) {
      return decoded;
    }
    throw _toException(response.statusCode, decoded);
  }

  static ApiException _toException(int status, dynamic body) {
    if (body is Map<String, dynamic>) {
      final fieldErrors = (body['fieldErrors'] as Map<String, dynamic>? ?? {})
          .map((key, value) => MapEntry(key, value.toString()));
      return ApiException(
        statusCode: status,
        code: body['code'] as String? ?? 'ERROR',
        message: body['message'] as String? ?? 'Đã có lỗi xảy ra.',
        fieldErrors: fieldErrors,
      );
    }
    return ApiException(
      statusCode: status,
      code: status == 401 ? 'UNAUTHORIZED' : 'ERROR',
      message: status == 401
          ? 'Phiên đăng nhập đã hết hạn, vui lòng đăng nhập lại.'
          : 'Đã có lỗi xảy ra (HTTP $status).',
    );
  }
}
