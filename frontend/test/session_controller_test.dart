import 'dart:async';
import 'dart:convert';

import 'package:cx_shield/core/api/api_client.dart';
import 'package:cx_shield/core/models/account_models.dart';
import 'package:cx_shield/core/session/session_controller.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';
import 'package:supabase_flutter/supabase_flutter.dart';

class FakeMfa extends Fake implements GoTrueMFAApi {
  AuthenticatorAssuranceLevels current = AuthenticatorAssuranceLevels.aal1;
  AuthenticatorAssuranceLevels next = AuthenticatorAssuranceLevels.aal1;

  @override
  AuthMFAGetAuthenticatorAssuranceLevelResponse getAuthenticatorAssuranceLevel() =>
      AuthMFAGetAuthenticatorAssuranceLevelResponse(
        currentLevel: current,
        nextLevel: next,
        currentAuthenticationMethods: const [],
      );
}

class FakeAuth extends Fake implements GoTrueClient {
  final events = StreamController<AuthState>.broadcast();
  final fakeMfa = FakeMfa();
  int signOutCount = 0;
  Session? session;

  @override
  Stream<AuthState> get onAuthStateChange => events.stream;

  @override
  User? get currentUser => session?.user;

  @override
  Session? get currentSession => session;

  @override
  GoTrueMFAApi get mfa => fakeMfa;

  @override
  Future<void> signOut({SignOutScope scope = SignOutScope.local}) async => signOutCount++;
}

void main() {
  const business = {'id': 'b1', 'brandName': 'Maison'};
  const me = {
    'userId': 'u1',
    'email': 'chu@example.com',
    'onboarded': true,
    'memberships': [
      {'membershipId': 'm1', 'role': 'OWNER', 'business': business},
    ],
  };
  const branches = [
    {'id': 'c1', 'businessId': 'b1', 'code': 'CN01', 'name': 'Quận 1'},
    {'id': 'c2', 'businessId': 'b1', 'code': 'CN02', 'name': 'Quận 3'},
  ];

  late FakeAuth auth;
  late Map<String, http.Response Function()> routes;
  late SessionController session;

  http.Response ok(Object body) => http.Response.bytes(utf8.encode(jsonEncode(body)), 200);

  setUp(() {
    auth = FakeAuth();
    routes = {
      '/api/v1/me': () => ok(me),
      '/api/v1/businesses/b1/branches': () => ok(branches),
      '/api/v1/security/sso-status': () => ok({'satisfied': true}),
    };
    final api = ApiClient(
      baseUrl: 'http://api.test',
      accessToken: () => 'token',
      httpClient: MockClient((request) async => routes[request.url.path]!()),
    );
    session = SessionController(api: api, auth: auth);
  });

  tearDown(() {
    session.dispose();
    auth.events.close();
  });

  Session userSession(String id) => Session(
        accessToken: 'token',
        tokenType: 'bearer',
        user: User(id: id, appMetadata: const {}, userMetadata: const {}, aud: 'authenticated', createdAt: ''),
      );

  test('tải hồ sơ, cơ sở và chọn chi nhánh đầu tiên', () async {
    await session.reloadProfile();

    expect(session.status, SessionStatus.ready);
    expect(session.isOnboarded, isTrue);
    expect(session.membership?.role, 'OWNER');
    expect(session.business?.brandName, 'Maison');
    expect(session.branches, hasLength(2));
    expect(session.selectedBranch?.id, 'c1');
  });

  test('tải lại vẫn giữ chi nhánh đang chọn', () async {
    await session.reloadProfile();
    session.selectBranch(session.branches.last);

    await session.reloadProfile();

    expect(session.selectedBranch?.id, 'c2');
  });

  test('phiên aal1 có 2FA thì dừng ở mfaRequired, xác thực xong mới tải hồ sơ', () async {
    auth.fakeMfa.next = AuthenticatorAssuranceLevels.aal2;

    await session.reloadProfile();

    expect(session.status, SessionStatus.mfaRequired);
    expect(session.mfaRequired, isTrue);
    expect(session.me, isNull);

    auth.fakeMfa.current = AuthenticatorAssuranceLevels.aal2;
    await session.completeMfaVerification();

    expect(session.status, SessionStatus.ready);
    expect(session.mfaRequired, isFalse);
    expect(session.me?.userId, 'u1');
  });

  test('mã dự phòng được backend xác thực thì vào được dù Supabase vẫn aal1', () async {
    auth.fakeMfa.next = AuthenticatorAssuranceLevels.aal2;
    await session.reloadProfile();
    expect(session.status, SessionStatus.mfaRequired);

    await session.completeMfaVerification(recoveryCode: true);

    expect(session.status, SessionStatus.ready);
    expect(session.mfaRequired, isFalse);
  });

  test('phiên không thỏa SSO thì đăng xuất và giữ lý do', () async {
    routes['/api/v1/security/sso-status'] =
        () => ok({'satisfied': false, 'reason': 'Cơ sở yêu cầu đăng nhập bằng Google Workspace.'});

    await session.reloadProfile();

    expect(session.status, SessionStatus.signedOut);
    expect(session.authBlockMessage, contains('Google Workspace'));
    expect(auth.signOutCount, 1);
  });

  test('phiên bị thu hồi từ thiết bị khác thì đăng xuất và giữ lý do', () async {
    routes['/api/v1/me'] = () => http.Response.bytes(
          utf8.encode(jsonEncode({
            'code': 'SESSION_REVOKED',
            'message': 'Phiên đăng nhập này đã bị thu hồi từ thiết bị khác.'
          })),
          401,
        );

    await session.reloadProfile();

    expect(session.status, SessionStatus.signedOut);
    expect(session.authBlockMessage, contains('thu hồi'));
    expect(auth.signOutCount, 1);
  });

  test('chưa có cơ sở thì không gọi danh sách chi nhánh', () async {
    routes['/api/v1/me'] = () => ok({'userId': 'u1', 'onboarded': false, 'memberships': <Object>[]});
    routes.remove('/api/v1/businesses/b1/branches');

    await session.reloadProfile();

    expect(session.status, SessionStatus.ready);
    expect(session.isOnboarded, isFalse);
    expect(session.membership, isNull);
    expect(session.selectedBranch, isNull);
  });

  test('lỗi máy chủ chuyển sang profileError', () async {
    routes['/api/v1/me'] = () => http.Response.bytes(
          utf8.encode(jsonEncode({'code': 'UPSTREAM_ERROR', 'message': 'Không kết nối được.'})),
          502,
        );

    await session.reloadProfile();

    expect(session.status, SessionStatus.profileError);
    expect(session.profileError, 'Không kết nối được.');
  });

  test('token hết hạn thì tự đăng xuất', () async {
    routes['/api/v1/me'] = () => http.Response('', 401);

    await session.reloadProfile();

    expect(auth.signOutCount, 1);
    expect(session.status, SessionStatus.signedOut);
  });

  test('chọn chi nhánh báo cho giao diện cập nhật', () async {
    await session.reloadProfile();
    var notified = 0;
    session.addListener(() => notified++);

    session.selectBranch(const Branch(id: 'c2', businessId: 'b1', code: 'CN02', name: 'Quận 3'));

    expect(session.selectedBranch?.id, 'c2');
    expect(notified, 1);
  });

  test('syncBranches cập nhật danh sách và giữ chi nhánh đang chọn', () async {
    await session.reloadProfile();
    session.selectBranch(session.branches.last);

    session.syncBranches(const [
      Branch(id: 'c1', businessId: 'b1', code: 'CN01', name: 'Quận 1'),
      Branch(id: 'c2', businessId: 'b1', code: 'CN02', name: 'Quận 3 mới'),
      Branch(id: 'c3', businessId: 'b1', code: 'CN03', name: 'Thủ Đức'),
    ]);

    expect(session.branches, hasLength(3));
    expect(session.selectedBranch?.id, 'c2');
    expect(session.selectedBranch?.name, 'Quận 3 mới');
  });

  test('đăng xuất xoá toàn bộ hồ sơ', () async {
    await session.reloadProfile();

    await session.signOut();

    expect(auth.signOutCount, 1);
    expect(session.status, SessionStatus.signedOut);
    expect(session.me, isNull);
    expect(session.branches, isEmpty);
    expect(session.selectedBranch, isNull);
  });

  test('không có phiên lúc mở app thì về trạng thái chưa đăng nhập', () async {
    auth.events.add(const AuthState(AuthChangeEvent.initialSession, null));
    await pumpEventQueue();

    expect(session.status, SessionStatus.signedOut);
  });

  test('link đăng nhập lỗi lúc mở app và chưa có phiên thì về màn đăng nhập', () async {
    auth.events.addError(const AuthException('Code verifier could not be found in local storage.'));
    await pumpEventQueue();

    expect(session.status, SessionStatus.signedOut);
  });

  test('link đăng nhập lỗi nhưng đã có phiên lưu sẵn thì vẫn tải hồ sơ', () async {
    auth.session = userSession('u1');

    auth.events.addError(const AuthException('Code verifier could not be found in local storage.'));
    await pumpEventQueue();

    expect(session.status, SessionStatus.ready);
    expect(session.me?.userId, 'u1');
  });

  test('lỗi xác thực sau khi đã đăng nhập không làm mất hồ sơ', () async {
    await session.reloadProfile();

    auth.events.addError(const AuthException('Token refresh failed'));
    await pumpEventQueue();

    expect(session.status, SessionStatus.ready);
    expect(session.me?.userId, 'u1');
  });

  test('sự kiện đăng nhập tải hồ sơ', () async {
    auth.events.add(AuthState(AuthChangeEvent.signedIn, userSession('u1')));
    await pumpEventQueue();

    expect(session.status, SessionStatus.ready);
    expect(session.me?.userId, 'u1');
  });

  test('sự kiện đăng nhập lặp lại của cùng người dùng không tải lại', () async {
    await session.reloadProfile();
    var notified = 0;
    session.addListener(() => notified++);

    auth.events.add(AuthState(AuthChangeEvent.signedIn, userSession('u1')));
    await pumpEventQueue();

    expect(notified, 0);
  });

  test('sự kiện đăng xuất từ Supabase xoá hồ sơ', () async {
    await session.reloadProfile();

    auth.events.add(const AuthState(AuthChangeEvent.signedOut, null));
    await pumpEventQueue();

    expect(session.status, SessionStatus.signedOut);
    expect(session.me, isNull);
  });

  // SCRUM-597 / D6-12: thoát phiên hỗ trợ phải trả lại chi nhánh của cơ sở mình, không
  // được giữ chi nhánh của cơ sở vừa hỗ trợ (người dùng sẽ xem nhầm dữ liệu).
  group('phiên hỗ trợ', () {
    const supportBusiness = {'id': 'b2', 'brandName': 'QA Test Branch 01'};
    const meWithSupport = {
      'userId': 'u1',
      'email': 'chu@example.com',
      'onboarded': true,
      'memberships': [
        {'membershipId': 'm1', 'role': 'OWNER', 'business': business},
        {'membershipId': 'm2', 'role': 'SUPPORT', 'business': supportBusiness},
      ],
    };
    const supportBranches = [
      {'id': 's1', 'businessId': 'b2', 'code': 'QA01', 'name': 'QA Test Br 01'},
      {'id': 's2', 'businessId': 'b2', 'code': 'QA02', 'name': 'QA Test Br 02'},
    ];

    void useSupportGrant() {
      routes['/api/v1/me'] = () => ok(meWithSupport);
      routes['/api/v1/businesses/b2/branches'] = () => ok(supportBranches);
    }

    test('vào phiên hỗ trợ thì chuyển sang chi nhánh của cơ sở được hỗ trợ', () async {
      useSupportGrant();
      await session.reloadProfile();

      await session.enterSupportBusiness('b2');

      expect(session.impersonating, isTrue);
      expect(session.business?.id, 'b2');
      expect(session.branches, hasLength(2));
      expect(session.branches.every((b) => b.businessId == 'b2'), isTrue);
      expect(session.selectedBranch?.id, 's1');
    });

    test('thoát phiên hỗ trợ trả lại chi nhánh đang chọn của cơ sở mình', () async {
      useSupportGrant();
      await session.reloadProfile();
      session.selectBranch(session.branches.last); // c2 — chi nhánh riêng đang xem

      await session.enterSupportBusiness('b2');
      expect(session.selectedBranch?.businessId, 'b2');

      await session.exitSupportBusiness();

      expect(session.impersonating, isFalse);
      expect(session.business?.id, 'b1');
      expect(session.business?.brandName, 'Maison');
      expect(session.branches, hasLength(2));
      expect(session.branches.every((b) => b.businessId == 'b1'), isTrue);
      expect(session.selectedBranch?.businessId, 'b1');
      expect(session.selectedBranch?.id, 'c2');
    });

    test('thoát ngay sau khi vào (chưa đổi chi nhánh) vẫn về chi nhánh cũ', () async {
      useSupportGrant();
      await session.reloadProfile();
      session.selectBranch(session.branches.first); // c1

      await session.enterSupportBusiness('b2');
      await session.exitSupportBusiness();

      expect(session.selectedBranch?.id, 'c1');
      expect(session.selectedBranch?.businessId, 'b1');
    });

    test('thoát khi không ở trong phiên hỗ trợ thì không tải lại hồ sơ', () async {
      useSupportGrant();
      await session.reloadProfile();
      var meCalls = 0;
      routes['/api/v1/me'] = () {
        meCalls++;
        return ok(meWithSupport);
      };

      await session.exitSupportBusiness();

      expect(meCalls, 0);
      expect(session.selectedBranch?.id, 'c1');
    });

    test('đổi cơ sở hỗ trợ lần hai không ghi đè mốc quay về', () async {
      useSupportGrant();
      routes['/api/v1/businesses/b3/branches'] = () => ok(supportBranches);
      routes['/api/v1/me'] = () => ok({
            'userId': 'u1',
            'onboarded': true,
            'memberships': [
              {'membershipId': 'm1', 'role': 'OWNER', 'business': business},
              {'membershipId': 'm2', 'role': 'SUPPORT', 'business': supportBusiness},
              {'membershipId': 'm3', 'role': 'SUPPORT', 'business': const {'id': 'b3', 'brandName': 'Cơ sở 3'}},
            ],
          });
      await session.reloadProfile();
      session.selectBranch(session.branches.last); // c2

      await session.enterSupportBusiness('b2');
      await session.enterSupportBusiness('b3');
      await session.exitSupportBusiness();

      expect(session.business?.id, 'b1');
      expect(session.selectedBranch?.id, 'c2');
    });

    // SCRUM-597 (retest 11/12): một lượt tải hồ sơ chậm phát sinh trong lúc đang hỗ trợ có thể
    // về sau khi đã thoát và ghi đè chi nhánh của cơ sở mình bằng chi nhánh của cơ sở vừa hỗ trợ.
    test('lượt tải cũ không ghi đè chi nhánh sau khi đã thoát phiên hỗ trợ', () async {
      final gate = Completer<void>();
      var supportBranchCalls = 0;
      final client = MockClient((request) async {
        final path = request.url.path;
        if (path == '/api/v1/me') return ok(meWithSupport);
        if (path == '/api/v1/businesses/b1/branches') return ok(branches);
        if (path == '/api/v1/businesses/b2/branches') {
          supportBranchCalls++;
          // Lượt thứ hai là của lần tải chậm: đã chọn xong cơ sở b2 rồi mới kẹt mạng.
          if (supportBranchCalls == 2) await gate.future;
          return ok(supportBranches);
        }
        if (path == '/api/v1/security/sso-status') return ok({'satisfied': true});
        return http.Response('{}', 404);
      });
      final slowApi = ApiClient(baseUrl: 'http://api.test', accessToken: () => 'token', httpClient: client);
      final slowSession = SessionController(api: slowApi, auth: FakeAuth());
      addTearDown(slowSession.dispose);

      await slowSession.reloadProfile();
      slowSession.selectBranch(slowSession.branches.last); // c2
      await slowSession.enterSupportBusiness('b2');
      expect(slowSession.selectedBranch?.businessId, 'b2');

      final stale = slowSession.reloadProfile();
      await pumpEventQueue();

      await slowSession.exitSupportBusiness();
      gate.complete();
      await stale;

      expect(slowSession.branches, hasLength(2));
      expect(slowSession.branches.every((b) => b.businessId == 'b1'), isTrue);
      expect(slowSession.selectedBranch?.businessId, 'b1');
      expect(slowSession.selectedBranch?.id, 'c2');
    });
  });
}
