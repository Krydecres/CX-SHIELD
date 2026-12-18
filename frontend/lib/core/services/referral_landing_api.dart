import 'dart:convert';

import 'package:http/http.dart' as http;

import '../config/app_config.dart';

/// SCRUM-294 (E25.2 / M2-04): Dữ liệu trang nhận quà dành cho người được giới thiệu.
class ReferralLandingInfo {
  const ReferralLandingInfo({
    required this.referralId,
    required this.code,
    this.businessId,
    required this.businessName,
    this.branchName,
    required this.primaryColor,
    this.logoUrl,
    required this.referrerDisplayName,
    required this.rewardName,
    this.rewardDescription,
    required this.rewardType,
    required this.rewardValue,
    required this.status,
    required this.totalClicks,
    required this.totalClaims,
  });

  factory ReferralLandingInfo.fromJson(Map<String, dynamic> json) => ReferralLandingInfo(
    referralId: json['referralId'] as String? ?? '',
    code: json['code'] as String? ?? '',
    businessId: json['businessId'] as String?,
    businessName: json['businessName'] as String? ?? 'CX-SHIELD Partner',
    branchName: json['branchName'] as String?,
    primaryColor: json['primaryColor'] as String? ?? '#1E3A8A',
    logoUrl: json['logoUrl'] as String?,
    referrerDisplayName: json['referrerDisplayName'] as String? ?? 'Một người bạn của bạn',
    rewardName: json['rewardName'] as String? ?? 'Ưu đãi chào mừng khách mới',
    rewardDescription: json['rewardDescription'] as String?,
    rewardType: json['rewardType'] as String? ?? 'DISCOUNT_PERCENT',
    rewardValue: (json['rewardValue'] as num?)?.toInt() ?? 15,
    status: json['status'] as String? ?? 'PENDING',
    totalClicks: (json['totalClicks'] as num?)?.toInt() ?? 0,
    totalClaims: (json['totalClaims'] as num?)?.toInt() ?? 0,
  );

  final String referralId;
  final String code;
  final String? businessId;
  final String businessName;
  final String? branchName;
  final String primaryColor;
  final String? logoUrl;
  final String referrerDisplayName;
  final String rewardName;
  final String? rewardDescription;
  final String rewardType;
  final int rewardValue;
  final String status;
  final int totalClicks;
  final int totalClaims;
}

class ClaimedReferralVoucher {
  const ClaimedReferralVoucher({
    required this.referralId,
    required this.code,
    required this.voucherId,
    required this.voucherCode,
    required this.rewardName,
    required this.rewardType,
    required this.rewardValue,
    required this.businessName,
    this.expiresAt,
    required this.alreadyClaimed,
    required this.message,
  });

  factory ClaimedReferralVoucher.fromJson(Map<String, dynamic> json) => ClaimedReferralVoucher(
    referralId: json['referralId'] as String? ?? '',
    code: json['code'] as String? ?? '',
    voucherId: json['voucherId'] as String? ?? '',
    voucherCode: json['voucherCode'] as String? ?? '',
    rewardName: json['rewardName'] as String? ?? '',
    rewardType: json['rewardType'] as String? ?? 'DISCOUNT_PERCENT',
    rewardValue: (json['rewardValue'] as num?)?.toInt() ?? 0,
    businessName: json['businessName'] as String? ?? '',
    expiresAt: json['expiresAt'] is String ? DateTime.tryParse(json['expiresAt'] as String)?.toLocal() : null,
    alreadyClaimed: json['alreadyClaimed'] == true,
    message: json['message'] as String? ?? 'Nhận voucher thành công!',
  );

  final String referralId;
  final String code;
  final String voucherId;
  final String voucherCode;
  final String rewardName;
  final String rewardType;
  final int rewardValue;
  final String businessName;
  final DateTime? expiresAt;
  final bool alreadyClaimed;
  final String message;
}

class ReferralLandingApi {
  ReferralLandingApi({http.Client? client, String? baseUrl})
      : _client = client ?? http.Client(),
        _baseUrl = (baseUrl ?? AppConfig.apiBaseUrl).replaceAll(RegExp(r'/+$'), '');

  final http.Client _client;
  final String _baseUrl;

  Future<ReferralLandingInfo> fetchLanding(String code) async {
    final uri = Uri.parse('$_baseUrl/api/v1/public/referrals/${Uri.encodeComponent(code.trim())}');
    final res = await _client.get(uri, headers: const {'Accept': 'application/json'});
    final body = jsonDecode(utf8.decode(res.bodyBytes)) as Map<String, dynamic>;
    if (res.statusCode >= 200 && res.statusCode < 300) {
      final data = (body['data'] ?? body) as Map<String, dynamic>;
      return ReferralLandingInfo.fromJson(data);
    }
    throw Exception(body['message'] as String? ?? 'Không tìm thấy liên kết giới thiệu.');
  }

  Future<ClaimedReferralVoucher> claimVoucher({
    required String code,
    required String refereePhone,
    String? refereeName,
  }) async {
    final uri = Uri.parse('$_baseUrl/api/v1/public/referrals/${Uri.encodeComponent(code.trim())}/claim');
    final res = await _client.post(
      uri,
      headers: const {'Accept': 'application/json', 'Content-Type': 'application/json'},
      body: jsonEncode({
        'refereePhone': refereePhone.trim(),
        if (refereeName != null && refereeName.trim().isNotEmpty) 'refereeName': refereeName.trim(),
      }),
    );
    final body = jsonDecode(utf8.decode(res.bodyBytes)) as Map<String, dynamic>;
    if (res.statusCode >= 200 && res.statusCode < 300) {
      final data = (body['data'] ?? body) as Map<String, dynamic>;
      return ClaimedReferralVoucher.fromJson(data);
    }
    throw Exception(body['message'] as String? ?? 'Không thể nhận voucher, vui lòng thử lại.');
  }
}
