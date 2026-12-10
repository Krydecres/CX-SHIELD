import 'package:cx_shield/features/d6_01_account_security/security_models.dart';
import 'package:flutter_test/flutter_test.dart';

void main() {
  group('SCRUM-504 (E32.3 qa-wb) — LoginSessionItem & LoginSessionsData', () {
    test('TC-WB-504-08a: parses full LoginSessionsData JSON and maps methodLabel', () {
      final data = LoginSessionsData.fromJson({
        'activeSessions': [
          {
            'id': 'sess-1',
            'deviceName': 'Chrome · Windows',
            'ipAddress': '113.161.10.2',
            'loginMethod': 'PASSWORD_2FA',
            'createdAt': '2026-12-10T08:00:00Z',
            'lastSeenAt': '2026-12-10T09:00:00Z',
            'revokedAt': null,
            'current': true,
          },
          {
            'id': 'sess-2',
            'deviceName': 'Safari · iOS',
            'ipAddress': '14.187.22.5',
            'loginMethod': 'GOOGLE_OAUTH_2FA',
            'createdAt': '2026-12-10T07:00:00Z',
            'lastSeenAt': '2026-12-10T08:30:00Z',
            'revokedAt': null,
            'current': false,
          },
        ],
        'recentHistory': [
          {
            'id': 'sess-3',
            'deviceName': 'Firefox · Linux',
            'ipAddress': '14.187.22.5',
            'loginMethod': 'GOOGLE_OAUTH',
            'createdAt': '2026-12-09T10:00:00Z',
            'lastSeenAt': '2026-12-09T11:00:00Z',
            'revokedAt': '2026-12-09T12:00:00Z',
            'current': false,
          },
        ],
        'anomalyWarning': 'Phát hiện đăng nhập từ nhiều IP',
      });

      expect(data.activeSessions, hasLength(2));
      expect(data.activeSessions.first.current, isTrue);
      expect(data.activeSessions.first.methodLabel, 'Mật khẩu + 2FA');
      expect(data.activeSessions.first.isRevoked, isFalse);
      expect(data.activeSessions.last.methodLabel, 'Google OAuth + 2FA');

      expect(data.recentHistory, hasLength(1));
      expect(data.recentHistory.first.isRevoked, isTrue);
      expect(data.recentHistory.first.methodLabel, 'Google OAuth');
      expect(data.anomalyWarning, contains('nhiều IP'));
    });

    test('TC-WB-504-08b: applies safe defaults when optional fields are missing', () {
      final item = LoginSessionItem.fromJson({'id': 'sess-min'});
      expect(item.deviceName, 'Thiết bị');
      expect(item.ipAddress, 'Không rõ');
      expect(item.loginMethod, 'PASSWORD');
      expect(item.methodLabel, 'Mật khẩu');
      expect(item.current, isFalse);
      expect(item.isRevoked, isFalse);
    });
  });
}
