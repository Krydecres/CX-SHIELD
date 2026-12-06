import '../../core/api/api_client.dart';

enum VoucherRedemptionMethod {
  pos('POS'),
  manualCode('MANUAL_CODE'),
  qrScan('QR_SCAN');

  const VoucherRedemptionMethod(this.apiValue);

  final String apiValue;
}

class VoucherRedemptionResult {
  const VoucherRedemptionResult({
    required this.method,
    this.voucherCode,
    this.rewardName,
    this.rewardType,
    this.rewardValue,
  });

  factory VoucherRedemptionResult.fromJson(Map<String, dynamic> json) =>
      VoucherRedemptionResult(
        method: json['method'] as String,
        voucherCode: json['voucherCode'] as String?,
        rewardName: json['rewardName'] as String?,
        rewardType: json['rewardType'] as String?,
        rewardValue: (json['rewardValue'] as num?)?.toInt(),
      );

  final String method;
  final String? voucherCode;
  final String? rewardName;
  final String? rewardType;
  final int? rewardValue;
}

class VoucherRedemptionApi {
  VoucherRedemptionApi(this._api);

  final ApiClient _api;

  Future<VoucherRedemptionResult> redeem({
    required String businessId,
    required String branchId,
    String? voucherCode,
    required VoucherRedemptionMethod method,
  }) async {
    final response = await _api.post(
      '/businesses/$businessId/voucher-redemptions',
      {
        'branchId': branchId,
        'voucherCode': voucherCode,
        'method': method.apiValue,
      },
    ) as Map<String, dynamic>;
    return VoucherRedemptionResult.fromJson(response);
  }
}
