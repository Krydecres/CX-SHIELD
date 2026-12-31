/// X4-03 · Cảnh báo khẩn: cuộc gọi / SMS Flash (E26.2).
class UrgentSettings {
  const UrgentSettings({
    required this.enabled,
    required this.phones,
    required this.smsFlash,
    required this.voiceCall,
    required this.onUrgentCallback,
    required this.onCrisis,
    this.smsConfigured = false,
    this.voiceConfigured = false,
  });

  factory UrgentSettings.fromJson(Map<String, dynamic> json) => UrgentSettings(
        enabled: json['enabled'] as bool? ?? false,
        phones: (json['phones'] as List<dynamic>? ?? const []).cast<String>(),
        smsFlash: json['smsFlash'] as bool? ?? true,
        voiceCall: json['voiceCall'] as bool? ?? false,
        onUrgentCallback: json['onUrgentCallback'] as bool? ?? true,
        onCrisis: json['onCrisis'] as bool? ?? true,
        smsConfigured: json['smsConfigured'] as bool? ?? false,
        voiceConfigured: json['voiceConfigured'] as bool? ?? false,
      );

  Map<String, dynamic> toJson() => {
        'enabled': enabled,
        'phones': phones,
        'smsFlash': smsFlash,
        'voiceCall': voiceCall,
        'onUrgentCallback': onUrgentCallback,
        'onCrisis': onCrisis,
        'smsConfigured': smsConfigured,
        'voiceConfigured': voiceConfigured,
      };

  final bool enabled;
  final List<String> phones;
  final bool smsFlash;
  final bool voiceCall;
  final bool onUrgentCallback;
  final bool onCrisis;
  final bool smsConfigured;
  final bool voiceConfigured;
}

class UrgentAlert {
  const UrgentAlert({
    required this.feedbackId,
    this.customerPhone,
    this.comment,
    required this.urgentCallback,
    required this.crisis,
    this.starRating,
    this.tableCode,
    this.submittedAt,
    required this.sentCount,
    required this.failedCount,
    this.errors,
    this.acknowledgedAt,
    this.acknowledgedBy,
  });

  factory UrgentAlert.fromJson(Map<String, dynamic> json) => UrgentAlert(
        feedbackId: json['feedbackId'] as String,
        customerPhone: json['customerPhone'] as String?,
        comment: json['comment'] as String?,
        urgentCallback: json['urgentCallback'] as bool? ?? false,
        crisis: json['crisis'] as bool? ?? false,
        starRating: json['starRating'] as int?,
        tableCode: json['tableCode'] as String?,
        submittedAt: json['submittedAt'] == null ? null : DateTime.parse(json['submittedAt'] as String).toLocal(),
        sentCount: (json['sentCount'] as num?)?.toInt() ?? 0,
        failedCount: (json['failedCount'] as num?)?.toInt() ?? 0,
        errors: json['errors'] as String?,
        acknowledgedAt:
            json['acknowledgedAt'] == null ? null : DateTime.parse(json['acknowledgedAt'] as String).toLocal(),
        acknowledgedBy: json['acknowledgedBy'] as String?,
      );

  final String feedbackId;
  final String? customerPhone;
  final String? comment;
  final bool urgentCallback;
  final bool crisis;
  final int? starRating;
  final String? tableCode;
  final DateTime? submittedAt;
  final int sentCount;
  final int failedCount;
  final String? errors;
  final DateTime? acknowledgedAt;
  final String? acknowledgedBy;

  bool get open => acknowledgedAt == null;
}

class UrgentDelivery {
  const UrgentDelivery({required this.channel, required this.recipient, required this.sent, this.error});

  factory UrgentDelivery.fromJson(Map<String, dynamic> json) => UrgentDelivery(
        channel: json['channel'] as String? ?? '',
        recipient: json['recipient'] as String? ?? '',
        sent: json['sent'] as bool? ?? false,
        error: json['error'] as String?,
      );

  final String channel;
  final String recipient;
  final bool sent;
  final String? error;
}

String formatTime(DateTime? t) {
  if (t == null) return '—';
  String two(int v) => v.toString().padLeft(2, '0');
  return '${two(t.hour)}:${two(t.minute)} ${two(t.day)}/${two(t.month)}';
}
