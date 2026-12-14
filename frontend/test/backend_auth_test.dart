import 'dart:convert';

import 'package:cx_shield/core/api/api_client.dart';
import 'package:cx_shield/core/auth/backend_auth.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';
import 'package:shared_preferences/shared_preferences.dart';

void main() {
  setUp(() => SharedPreferences.setMockInitialValues({}));

  http.Response tokens(String access, DateTime expiresAt) => http.Response(
        jsonEncode({
          'accessToken': access,
          'refreshToken': 'refresh-$access',
          'tokenType': 'bearer',
          'expiresIn': 3600,
          'expiresAt': expiresAt.toUtc().toIso8601String(),
        }),
        200,
        headers: {'content-type': 'application/json'},
      );

  test('đăng nhập lưu token, khôi phục được ở lần mở app sau', () async {
    final requests = <http.Request>[];
    final auth = BackendAuth(
      baseUrl: 'http://api',
      httpClient: MockClient((request) async {
        requests.add(request);
        return tokens('a1', DateTime.now().add(const Duration(hours: 1)));
      }),
    );

    await auth.login('chu@example.com', 'MatKhau1234');

    expect(auth.signedIn, isTrue);
    expect(await auth.validAccessToken(), 'a1');
    expect(requests.single.url.toString(), 'http://api/api/v1/public/auth/login');
    expect(jsonDecode(requests.single.body), {'email': 'chu@example.com', 'password': 'MatKhau1234'});

    final reopened = BackendAuth(baseUrl: 'http://api', httpClient: MockClient((_) async => http.Response('', 500)));
    await reopened.restore();
    expect(reopened.accessToken, 'a1');
  });

  test('token sắp hết hạn thì tự làm mới bằng refresh token', () async {
    final paths = <String>[];
    final auth = BackendAuth(
      baseUrl: 'http://api',
      httpClient: MockClient((request) async {
        paths.add(request.url.path);
        if (request.url.path.endsWith('/login')) {
          return tokens('cu', DateTime.now().add(const Duration(seconds: 10)));
        }
        expect(jsonDecode(request.body), {'refreshToken': 'refresh-cu'});
        return tokens('moi', DateTime.now().add(const Duration(hours: 1)));
      }),
    );
    await auth.login('chu@example.com', 'MatKhau1234');

    expect(await auth.validAccessToken(), 'moi');
    expect(paths, ['/api/v1/public/auth/login', '/api/v1/public/auth/refresh']);
  });

  test('refresh bị từ chối (phiên đã thu hồi) thì xoá phiên', () async {
    final auth = BackendAuth(
      baseUrl: 'http://api',
      httpClient: MockClient((request) async {
        if (request.url.path.endsWith('/login')) {
          return tokens('cu', DateTime.now().add(const Duration(seconds: 5)));
        }
        return http.Response(jsonEncode({'code': 'SESSION_REVOKED', 'message': 'Phiên đã bị đăng xuất.'}), 401,
            headers: {'content-type': 'application/json; charset=utf-8'});
      }),
    );
    await auth.login('chu@example.com', 'MatKhau1234');

    await expectLater(auth.validAccessToken(), throwsA(isA<ApiException>()));
    expect(auth.signedIn, isFalse);
  });

  test('lỗi mạng khi làm mới token thì giữ phiên để thử lại', () async {
    final auth = BackendAuth(
      baseUrl: 'http://api',
      httpClient: MockClient((request) async {
        if (request.url.path.endsWith('/login')) {
          return tokens('cu', DateTime.now().add(const Duration(seconds: 5)));
        }
        throw http.ClientException('offline');
      }),
    );
    await auth.login('chu@example.com', 'MatKhau1234');

    await expectLater(auth.validAccessToken(), throwsA(isA<ApiException>()));
    expect(auth.signedIn, isTrue);
  });

  test('sai mật khẩu trả về thông báo tiếng Việt của backend', () async {
    final auth = BackendAuth(
      baseUrl: 'http://api',
      httpClient: MockClient((_) async => http.Response(
            jsonEncode({'code': 'INVALID_CREDENTIALS', 'message': 'Email hoặc mật khẩu không đúng.'}),
            401,
            headers: {'content-type': 'application/json; charset=utf-8'},
          )),
    );

    await expectLater(
      auth.login('chu@example.com', 'sai'),
      throwsA(isA<ApiException>().having((e) => e.message, 'message', 'Email hoặc mật khẩu không đúng.')),
    );
    expect(auth.signedIn, isFalse);
  });

  test('đăng ký gửi họ tên khi có, đăng xuất báo backend và xoá token', () async {
    final requests = <http.Request>[];
    final auth = BackendAuth(
      baseUrl: 'http://api',
      httpClient: MockClient((request) async {
        requests.add(request);
        if (request.url.path.endsWith('/logout')) return http.Response('', 204);
        return tokens('a1', DateTime.now().add(const Duration(hours: 1)));
      }),
    );

    await auth.register('moi@example.com', 'MatKhau1234', fullName: 'Nguyễn Văn A');
    await auth.signOut();

    expect(jsonDecode(requests.first.body)['fullName'], 'Nguyễn Văn A');
    expect(requests.last.url.path, '/api/v1/auth/logout');
    expect(requests.last.headers['Authorization'], 'Bearer a1');
    expect(auth.signedIn, isFalse);
    expect(await auth.validAccessToken(), isNull);
  });

  test('ApiClient tải ảnh lên bằng multipart và trả về URL', () async {
    late http.BaseRequest sent;
    final api = ApiClient(
      baseUrl: 'http://api',
      accessToken: () => 'tok',
      httpClient: MockClient.streaming((request, body) async {
        sent = request;
        await body.drain<void>();
        return http.StreamedResponse(
          Stream.value(utf8.encode(jsonEncode({'id': 'f1', 'url': 'http://api/api/v1/public/files/f1'}))),
          200,
        );
      }),
    );

    final url = await api.uploadFile(bytes: utf8.encode('png'), fileName: 'logo.png', contentType: 'image/png');

    expect(url, 'http://api/api/v1/public/files/f1');
    expect(sent.url.path, '/api/v1/files');
    expect(sent.headers['Authorization'], 'Bearer tok');
    expect(sent.headers['content-type'], startsWith('multipart/form-data'));
  });
}
