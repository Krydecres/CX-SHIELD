/// Mô hình dữ liệu màn D5-08 Kết nối POS (E10.1 · SCRUM-284).
library;

DateTime? _date(dynamic value) => value == null ? null : DateTime.tryParse(value.toString())?.toLocal();

Map<String, String> _stringMap(dynamic value) {
  if (value is! Map) return {};
  return value.map((key, v) => MapEntry(key.toString(), v?.toString() ?? ''));
}

/// Phần mềm POS và bảng ánh xạ trường mặc định (lấy từ backend, không cứng trên giao diện).
class PosProviderInfo {
  const PosProviderInfo({
    required this.code,
    required this.label,
    required this.supportsApi,
    required this.defaultMapping,
  });

  factory PosProviderInfo.fromJson(Map<String, dynamic> json) => PosProviderInfo(
        code: json['code'] as String,
        label: json['label'] as String? ?? json['code'] as String,
        supportsApi: json['supportsApi'] as bool? ?? false,
        defaultMapping: _stringMap(json['defaultMapping']),
      );

  final String code;
  final String label;
  final bool supportsApi;
  final Map<String, String> defaultMapping;
}

class PosIntegration {
  const PosIntegration({
    required this.id,
    required this.provider,
    required this.providerLabel,
    required this.supportsApi,
    required this.connectionName,
    this.clientId,
    required this.hasClientSecret,
    this.externalAccount,
    this.externalBranchId,
    this.webhookUrl,
    this.inboundTokenPrefix,
    required this.webhookRegistered,
    required this.fieldMapping,
    required this.status,
    this.lastError,
    this.lastConnectedAt,
    this.lastSyncedAt,
    required this.transactionCount,
  });

  factory PosIntegration.fromJson(Map<String, dynamic> json) => PosIntegration(
        id: json['id'] as String,
        provider: json['provider'] as String,
        providerLabel: json['providerLabel'] as String? ?? json['provider'] as String,
        supportsApi: json['supportsApi'] as bool? ?? false,
        connectionName: json['connectionName'] as String? ?? '',
        clientId: json['clientId'] as String?,
        hasClientSecret: json['hasClientSecret'] as bool? ?? false,
        externalAccount: json['externalAccount'] as String?,
        externalBranchId: json['externalBranchId'] as String?,
        webhookUrl: json['webhookUrl'] as String?,
        inboundTokenPrefix: json['inboundTokenPrefix'] as String?,
        webhookRegistered: json['webhookRegistered'] as bool? ?? false,
        fieldMapping: _stringMap(json['fieldMapping']),
        status: json['status'] as String? ?? 'PENDING',
        lastError: json['lastError'] as String?,
        lastConnectedAt: _date(json['lastConnectedAt']),
        lastSyncedAt: _date(json['lastSyncedAt']),
        transactionCount: (json['transactionCount'] as num?)?.toInt() ?? 0,
      );

  final String id;
  final String provider;
  final String providerLabel;
  final bool supportsApi;
  final String connectionName;
  final String? clientId;
  final bool hasClientSecret;
  final String? externalAccount;
  final String? externalBranchId;
  final String? webhookUrl;
  final String? inboundTokenPrefix;
  final bool webhookRegistered;
  final Map<String, String> fieldMapping;
  final String status;
  final String? lastError;
  final DateTime? lastConnectedAt;
  final DateTime? lastSyncedAt;
  final int transactionCount;

  bool get disabled => status == 'DISABLED';
}

/// Kết quả tạo kết nối / cấp lại mã: mã webhook và URL đầy đủ chỉ có ở đây.
class PosIntegrationWithToken {
  const PosIntegrationWithToken({required this.integration, required this.inboundToken, required this.webhookUrl});

  factory PosIntegrationWithToken.fromJson(Map<String, dynamic> json) => PosIntegrationWithToken(
        integration: PosIntegration.fromJson(json['integration'] as Map<String, dynamic>),
        inboundToken: json['inboundToken'] as String,
        webhookUrl: json['webhookUrl'] as String,
      );

  final PosIntegration integration;
  final String inboundToken;
  final String webhookUrl;
}

class PosTransaction {
  const PosTransaction({
    required this.id,
    required this.invoiceCode,
    this.tableCode,
    this.paidAt,
    required this.amount,
    this.customerPhone,
    this.customerName,
    required this.source,
    this.surveyChannel,
    this.surveyStatus,
  });

  factory PosTransaction.fromJson(Map<String, dynamic> json) => PosTransaction(
        id: json['id'] as String,
        invoiceCode: json['invoiceCode'] as String,
        tableCode: json['tableCode'] as String?,
        paidAt: _date(json['paidAt']),
        amount: (json['amount'] as num?)?.toInt() ?? 0,
        customerPhone: json['customerPhone'] as String?,
        customerName: json['customerName'] as String?,
        source: json['source'] as String? ?? 'WEBHOOK',
        surveyChannel: json['surveyChannel'] as String?,
        surveyStatus: json['surveyStatus'] as String?,
      );

  final String id;
  final String invoiceCode;
  final String? tableCode;
  final DateTime? paidAt;
  final int amount;
  final String? customerPhone;
  final String? customerName;
  final String source;
  final String? surveyChannel;
  final String? surveyStatus;
}

/// Trạng thái khảo sát của hoá đơn (SCRUM-285).
String posSurveyStatusLabel(String? status, String? channel) {
  final via = channel == 'SMS' ? ' (SMS)' : (channel == 'ZALO' ? ' (ZNS)' : '');
  return switch (status) {
    null => '—',
    'SCHEDULED' || 'PENDING' => 'Chờ gửi tin$via',
    'SENT' || 'DELIVERED' => 'Đã gửi tin$via',
    'FAILED' => 'Gửi tin lỗi$via',
    'OPENED' => 'Khách đã mở khảo sát',
    'RATED' => 'Khách đã đánh giá',
    _ => status,
  };
}

/// Cấu hình khảo sát sau thanh toán của một kết nối POS (SCRUM-285).
class PosSurveySettings {
  const PosSurveySettings({
    required this.surveyMode,
    required this.delayMinutes,
    required this.smsFallback,
    required this.messageTemplate,
    required this.billUrlPattern,
    required this.sampleInvoiceCode,
    required this.sampleUrl,
    required this.znsConfigured,
    required this.smsConfigured,
  });

  factory PosSurveySettings.fromJson(Map<String, dynamic> json) => PosSurveySettings(
        surveyMode: json['surveyMode'] as String? ?? 'BILL_QR',
        delayMinutes: (json['delayMinutes'] as num?)?.toInt() ?? 0,
        smsFallback: json['smsFallback'] as bool? ?? true,
        messageTemplate: json['messageTemplate'] as String? ?? '',
        billUrlPattern: json['billUrlPattern'] as String? ?? '',
        sampleInvoiceCode: json['sampleInvoiceCode'] as String? ?? '',
        sampleUrl: json['sampleUrl'] as String? ?? '',
        znsConfigured: json['znsConfigured'] as bool? ?? false,
        smsConfigured: json['smsConfigured'] as bool? ?? false,
      );

  final String surveyMode;
  final int delayMinutes;
  final bool smsFallback;
  final String messageTemplate;
  final String billUrlPattern;
  final String sampleInvoiceCode;
  final String sampleUrl;
  final bool znsConfigured;
  final bool smsConfigured;
}

const posSurveyModes = {
  'NONE': 'Tắt khảo sát sau thanh toán',
  'BILL_QR': 'In QR trên bill',
  'ZNS': 'Gửi Zalo ZNS sau thanh toán',
  'BOTH': 'In QR trên bill và gửi Zalo ZNS',
};

class PosSyncResult {
  const PosSyncResult({required this.received, required this.saved, required this.skipped, required this.messages});

  factory PosSyncResult.fromJson(Map<String, dynamic> json) => PosSyncResult(
        received: (json['received'] as num?)?.toInt() ?? 0,
        saved: (json['saved'] as num?)?.toInt() ?? 0,
        skipped: (json['skipped'] as num?)?.toInt() ?? 0,
        messages: (json['messages'] as List<dynamic>? ?? const []).map((e) => e.toString()).toList(),
      );

  final int received;
  final int saved;
  final int skipped;
  final List<String> messages;
}

class PosExternalBranch {
  const PosExternalBranch({required this.id, required this.name});

  factory PosExternalBranch.fromJson(Map<String, dynamic> json) =>
      PosExternalBranch(id: json['id'].toString(), name: json['name'] as String? ?? '');

  final String id;
  final String name;
}

class PosConnectionTest {
  const PosConnectionTest({required this.ok, required this.message, required this.branches});

  factory PosConnectionTest.fromJson(Map<String, dynamic> json) => PosConnectionTest(
        ok: json['ok'] as bool? ?? false,
        message: json['message'] as String? ?? '',
        branches: (json['branches'] as List<dynamic>? ?? const [])
            .map((e) => PosExternalBranch.fromJson(e as Map<String, dynamic>))
            .toList(),
      );

  final bool ok;
  final String message;
  final List<PosExternalBranch> branches;
}

/// Dữ liệu gửi khi tạo / sửa kết nối.
class PosIntegrationInput {
  const PosIntegrationInput({
    required this.provider,
    required this.connectionName,
    this.clientId,
    this.clientSecret,
    this.externalAccount,
    this.externalBranchId,
    required this.fieldMapping,
    required this.enabled,
  });

  final String provider;
  final String connectionName;
  final String? clientId;
  final String? clientSecret;
  final String? externalAccount;
  final String? externalBranchId;
  final Map<String, String> fieldMapping;
  final bool enabled;

  Map<String, dynamic> toJson() => {
        'provider': provider,
        'connectionName': connectionName,
        'clientId': clientId,
        'clientSecret': clientSecret,
        'externalAccount': externalAccount,
        'externalBranchId': externalBranchId,
        'fieldMapping': fieldMapping,
        'enabled': enabled,
      };
}

/// Nhãn tiếng Việt cho các khoá của bảng ánh xạ trường (thứ tự hiển thị).
const posMappingLabels = <String, String>{
  'items': 'Danh sách hoá đơn trong JSON (để trống nếu mỗi lần gửi 1 hoá đơn)',
  'invoiceCode': 'Mã hoá đơn *',
  'amount': 'Số tiền khách trả *',
  'paidAt': 'Giờ thanh toán',
  'tableCode': 'Mã bàn',
  'customerPhone': 'SĐT khách',
  'customerName': 'Tên khách',
  'externalId': 'ID hoá đơn bên POS',
  'branchId': 'ID chi nhánh bên POS',
  'cashierCode': 'Mã nhân viên thu ngân (trùng mã nhân viên ở màn Nhân sự để tính báo cáo theo thu ngân)',
  'status': 'Trạng thái',
  'cancelledValues': 'Giá trị trạng thái coi là đã huỷ (cách nhau dấu phẩy, * = mọi giá trị)',
};
