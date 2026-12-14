import 'dart:convert';

import 'package:cx_shield/core/api/api_client.dart';
import 'package:cx_shield/features/d6_01_rewards/voucher_redemption_api.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:http/http.dart' as http;
import 'package:http/testing.dart';

void main() {
  test(
    'sends QR scan method using the deployed redemption RPC contract',
    () async {
      final api = VoucherRedemptionApi(
        ApiClient(
          baseUrl: 'http://api.test',
          accessToken: () => 'jwt',
          httpClient: MockClient((request) async {
            expect(request.method, 'POST');
            expect(jsonDecode(request.body), {
              'branchId': 'br-1',
              'voucherCode': 'CX-ABC123',
              'method': 'QR_SCAN',
            });
            return http.Response(
              jsonEncode({'redemptionId': 'red-1', 'method': 'QR_SCAN'}),
              200,
            );
          }),
        ),
      );

      final result = await api.redeem(
        businessId: 'b-1',
        branchId: 'br-1',
        voucherCode: 'CX-ABC123',
        method: VoucherRedemptionMethod.qrScan,
      );
      expect(result.method, 'QR_SCAN');
    },
  );
}
