/// D5-04 · Bản tin AI định kỳ (E11.3).
const digestChannels = {'EMAIL': 'Email', 'TELEGRAM': 'Telegram', 'ZALO': 'Zalo'};

const digestSections = {
  'OVERVIEW': 'Tổng quan',
  'BRANCHES': 'Chi nhánh',
  'COMPLAINTS': 'Khiếu nại',
  'TOPICS': 'Chủ đề góp ý',
  'RECOMMENDATIONS': 'Nhận định & đề xuất của AI',
};

const weekDays = {
  'MON': 'Thứ Hai',
  'TUE': 'Thứ Ba',
  'WED': 'Thứ Tư',
  'THU': 'Thứ Năm',
  'FRI': 'Thứ Sáu',
  'SAT': 'Thứ Bảy',
  'SUN': 'Chủ Nhật',
};

class DigestSettings {
  const DigestSettings({
    required this.enabled,
    required this.frequency,
    required this.sendDayTime,
    required this.channels,
    required this.sections,
    required this.extraRecipients,
    this.lastSentPeriod,
    this.lastError,
    this.aiConfigured = false,
    this.emailConfigured = false,
  });

  factory DigestSettings.fromJson(Map<String, dynamic> json) => DigestSettings(
        enabled: json['enabled'] as bool? ?? false,
        frequency: json['frequency'] as String? ?? 'WEEKLY',
        sendDayTime: json['sendDayTime'] as String? ?? 'MON 08:00',
        channels: (json['channels'] as List<dynamic>? ?? const []).cast<String>(),
        sections: (json['sections'] as List<dynamic>? ?? const []).cast<String>(),
        extraRecipients: (json['extraRecipients'] as List<dynamic>? ?? const []).cast<String>(),
        lastSentPeriod: json['lastSentPeriod'] as String?,
        lastError: json['lastError'] as String?,
        aiConfigured: json['aiConfigured'] as bool? ?? false,
        emailConfigured: json['emailConfigured'] as bool? ?? false,
      );

  Map<String, dynamic> toJson() => {
        'enabled': enabled,
        'frequency': frequency,
        'sendDayTime': sendDayTime,
        'channels': channels,
        'sections': sections,
        'extraRecipients': extraRecipients,
        'aiConfigured': aiConfigured,
        'emailConfigured': emailConfigured,
      };

  final bool enabled;
  final String frequency;
  final String sendDayTime;
  final List<String> channels;
  final List<String> sections;
  final List<String> extraRecipients;
  final String? lastSentPeriod;
  final String? lastError;
  final bool aiConfigured;
  final bool emailConfigured;

  /// "MON 08:00" → ("MON", "08:00"); "1 08:00" → ("1", "08:00").
  (String, String) get dayAndTime {
    final parts = sendDayTime.split(' ');
    return parts.length == 2 ? (parts[0], parts[1]) : (frequency == 'MONTHLY' ? '1' : 'MON', '08:00');
  }
}

class Digest {
  const Digest({required this.id, required this.period, required this.summary, required this.text, this.sentAt, this.createdAt});

  factory Digest.fromJson(Map<String, dynamic> json) => Digest(
        id: json['id'] as String,
        period: json['period'] as String? ?? '',
        summary: json['summary'] as String? ?? '',
        text: json['text'] as String? ?? '',
        sentAt: json['sentAt'] == null ? null : DateTime.parse(json['sentAt'] as String).toLocal(),
        createdAt: json['createdAt'] == null ? null : DateTime.parse(json['createdAt'] as String).toLocal(),
      );

  final String id;
  final String period;
  final String summary;
  final String text;
  final DateTime? sentAt;
  final DateTime? createdAt;
}

class DigestDelivery {
  const DigestDelivery({required this.channel, required this.recipient, required this.sent, this.error});

  factory DigestDelivery.fromJson(Map<String, dynamic> json) => DigestDelivery(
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

String describeDeliveries(List<DigestDelivery> list) {
  if (list.isEmpty) return '';
  final ok = list.where((d) => d.sent).length;
  final errors = list.where((d) => !d.sent).map((d) => '${d.channel}: ${d.error}').toSet().join(' · ');
  return 'Đã gửi $ok/${list.length}.${errors.isEmpty ? '' : ' $errors'}';
}
