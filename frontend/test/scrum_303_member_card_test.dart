import 'dart:convert';

import 'package:cx_shield/core/api/api_client.dart';
import 'package:cx_shield/screens/member_card_screen.dart';
import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';

void main() {
  testWidgets('shows points, tier, ledger and redeems a gift', (tester) async {
    var redeemed = false;
    final api = ApiClient(
      baseUrl: 'http://api.test',
      accessToken: () => null,
      httpClient: MockClient((request) async {
        if (request.method == 'GET') {
          return http.Response.bytes(
            utf8.encode(
              jsonEncode({
                'customerName': 'Lan',
                'points': 250,
                'tier': {
                  'name': 'Gold',
                  'minPoints': 200,
                  'privileges': 'Ưu đãi 10%',
                },
                'transactions': [
                  {
                    'id': 'tx',
                    'sourceType': 'SURVEY_COMPLETED',
                    'points': 10,
                    'description': 'Hoàn thành khảo sát',
                    'createdAt': '2026-12-01T10:00:00Z',
                  },
                ],
                'gifts': [
                  {
                    'id': 'gift-1',
                    'name': 'Cà phê miễn phí',
                    'points_cost': 100,
                    'type': 'FREE_ITEM',
                  },
                ],
              }),
            ),
            200,
          );
        }
        redeemed = true;
        expect(jsonDecode(request.body)['rewardId'], 'gift-1');
        return http.Response.bytes(
          utf8.encode(
            jsonEncode({
              'voucherCode': 'LC-ABC123',
              'pointsSpent': 100,
              'balance': 150,
            }),
          ),
          201,
        );
      }),
    );

    await tester.pumpWidget(
      MaterialApp(
        home: MemberCardScreen(token: 'signed-token', apiClient: api),
      ),
    );
    await tester.pumpAndSettle();
    expect(find.text('250 điểm'), findsOneWidget);
    expect(find.text('Gold'), findsOneWidget);
    expect(find.text('Hoàn thành khảo sát'), findsOneWidget);
    await tester.tap(find.text('Đổi'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Đổi quà'));
    await tester.pumpAndSettle();
    expect(redeemed, isTrue);
    expect(find.textContaining('LC-ABC123'), findsOneWidget);
  });
}
