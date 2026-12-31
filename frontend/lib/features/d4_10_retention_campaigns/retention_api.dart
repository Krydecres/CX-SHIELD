import 'dart:typed_data';

import '../../core/api/api_client.dart';

/// Mô hình kịch bản chăm sóc khách hàng cũ tự động (SCRUM-304 / E9.3 / D4-10).
class RetentionCampaign {
  const RetentionCampaign({
    required this.id,
    required this.businessId,
    this.branchId,
    required this.name,
    required this.triggerType,
    required this.triggerDays,
    required this.channel,
    required this.messageTemplate,
    this.rewardId,
    this.rewardLabel,
    required this.enabled,
    this.lastRunAt,
    required this.lastSentCount,
    required this.totalSentCount,
    this.pendingCount = 0,
    this.failedCount = 0,
    this.lastError,
  });

  final String id;
  final String businessId;
  final String? branchId;
  final String name;
  final String triggerType;
  final int triggerDays;
  final String channel;
  final String messageTemplate;
  final String? rewardId;
  final String? rewardLabel;
  final bool enabled;
  final DateTime? lastRunAt;
  final int lastSentCount;

  /// Số tin nhà cung cấp đã nhận gửi.
  final int totalSentCount;
  final int pendingCount;
  final int failedCount;
  final String? lastError;

  factory RetentionCampaign.fromJson(Map<String, dynamic> json) {
    return RetentionCampaign(
      id: json['id'] as String? ?? '',
      businessId: json['businessId'] as String? ?? '',
      branchId: json['branchId'] as String?,
      name: json['name'] as String? ?? '',
      triggerType: json['triggerType'] as String? ?? 'BIRTHDAY',
      triggerDays: (json['triggerDays'] as num?)?.toInt() ?? 0,
      channel: json['channel'] as String? ?? 'ZALO_OA',
      messageTemplate: json['messageTemplate'] as String? ?? '',
      rewardId: json['rewardId'] as String?,
      rewardLabel: json['rewardLabel'] as String?,
      enabled: json['enabled'] as bool? ?? true,
      lastRunAt: json['lastRunAt'] != null
          ? DateTime.tryParse(json['lastRunAt'] as String)
          : null,
      lastSentCount: (json['lastSentCount'] as num?)?.toInt() ?? 0,
      totalSentCount: (json['totalSentCount'] as num?)?.toInt() ?? 0,
      pendingCount: (json['pendingCount'] as num?)?.toInt() ?? 0,
      failedCount: (json['failedCount'] as num?)?.toInt() ?? 0,
      lastError: json['lastError'] as String?,
    );
  }
}

class RetentionCampaignList {
  const RetentionCampaignList({
    required this.items,
    required this.activeCount,
    required this.totalSentCount,
    required this.canManage,
  });

  final List<RetentionCampaign> items;
  final int activeCount;
  final int totalSentCount;
  final bool canManage;

  factory RetentionCampaignList.fromJson(Map<String, dynamic> json) {
    final raw = json['items'] as List<dynamic>? ?? const [];
    return RetentionCampaignList(
      items: raw
          .whereType<Map<String, dynamic>>()
          .map(RetentionCampaign.fromJson)
          .toList(),
      activeCount: (json['activeCount'] as num?)?.toInt() ?? 0,
      totalSentCount: (json['totalSentCount'] as num?)?.toInt() ?? 0,
      canManage: json['canManage'] as bool? ?? false,
    );
  }
}

class EligibleCustomerPreview {
  const EligibleCustomerPreview({
    this.customerId,
    required this.customerName,
    required this.customerPhone,
    required this.segment,
    required this.matchReason,
    required this.voucherCode,
    required this.renderedMessage,
  });

  final String? customerId;
  final String customerName;
  final String customerPhone;
  final String segment;
  final String matchReason;
  final String voucherCode;
  final String renderedMessage;

  factory EligibleCustomerPreview.fromJson(Map<String, dynamic> json) {
    return EligibleCustomerPreview(
      customerId: json['customerId'] as String?,
      customerName: json['customerName'] as String? ?? 'Khách hàng',
      customerPhone: json['customerPhone'] as String? ?? '',
      segment: json['segment'] as String? ?? '',
      matchReason: json['matchReason'] as String? ?? '',
      voucherCode: json['voucherCode'] as String? ?? '',
      renderedMessage: json['renderedMessage'] as String? ?? '',
    );
  }
}

class ExecuteCampaignResult {
  const ExecuteCampaignResult({
    required this.campaignId,
    required this.campaignName,
    required this.triggerType,
    required this.channel,
    required this.dryRun,
    required this.matchedCount,
    required this.sentCount,
    this.skippedCount = 0,
    required this.recipients,
  });

  final String campaignId;
  final String campaignName;
  final String triggerType;
  final String channel;
  final bool dryRun;
  final int matchedCount;
  final int sentCount;

  /// Khách khớp điều kiện nhưng đã nhận tin gần đây, hoặc cơ sở chưa có phần thưởng để cấp mã.
  final int skippedCount;
  final List<EligibleCustomerPreview> recipients;

  factory ExecuteCampaignResult.fromJson(Map<String, dynamic> json) {
    final raw = json['recipients'] as List<dynamic>? ?? const [];
    return ExecuteCampaignResult(
      campaignId: json['campaignId'] as String? ?? '',
      campaignName: json['campaignName'] as String? ?? '',
      triggerType: json['triggerType'] as String? ?? '',
      channel: json['channel'] as String? ?? '',
      dryRun: json['dryRun'] as bool? ?? true,
      matchedCount: (json['matchedCount'] as num?)?.toInt() ?? 0,
      sentCount: (json['sentCount'] as num?)?.toInt() ?? 0,
      skippedCount: (json['skippedCount'] as num?)?.toInt() ?? 0,
      recipients: raw
          .whereType<Map<String, dynamic>>()
          .map(EligibleCustomerPreview.fromJson)
          .toList(),
    );
  }
}

class RetentionApi {
  RetentionApi(this._api);

  final ApiClient _api;

  Future<RetentionCampaignList> listCampaigns(
    String businessId, {
    String? branchId,
  }) async {
    final query = branchId != null && branchId.isNotEmpty
        ? '?branchId=${Uri.encodeQueryComponent(branchId)}'
        : '';
    final data = await _api.get(
      '/businesses/$businessId/retention-campaigns$query',
    );
    return RetentionCampaignList.fromJson(data as Map<String, dynamic>);
  }

  Future<RetentionCampaign> createCampaign(
    String businessId,
    Map<String, dynamic> body,
  ) async {
    final data = await _api.post(
      '/businesses/$businessId/retention-campaigns',
      body,
    );
    return RetentionCampaign.fromJson(data as Map<String, dynamic>);
  }

  Future<RetentionCampaign> updateCampaign(
    String businessId,
    String campaignId,
    Map<String, dynamic> body,
  ) async {
    final data = await _api.put(
      '/businesses/$businessId/retention-campaigns/$campaignId',
      body,
    );
    return RetentionCampaign.fromJson(data as Map<String, dynamic>);
  }

  Future<void> deleteCampaign(String businessId, String campaignId) async {
    await _api.delete('/businesses/$businessId/retention-campaigns/$campaignId');
  }

  Future<ExecuteCampaignResult> executeCampaign(
    String businessId,
    String campaignId, {
    required bool dryRun,
  }) async {
    final data = await _api.post(
      '/businesses/$businessId/retention-campaigns/$campaignId/execute?dryRun=$dryRun',
      const {},
    );
    return ExecuteCampaignResult.fromJson(data as Map<String, dynamic>);
  }

  Future<Uint8List> exportExcel(String businessId, {String? branchId}) async {
    final query = branchId != null && branchId.isNotEmpty
        ? '?branchId=${Uri.encodeQueryComponent(branchId)}'
        : '';
    final bytes = await _api.getBytes(
      '/businesses/$businessId/retention-campaigns/export$query',
    );
    return Uint8List.fromList(bytes);
  }
}
