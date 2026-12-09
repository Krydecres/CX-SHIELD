import '../../core/api/api_client.dart';
import '../e33_3_support_tickets/ticket_api.dart';

/// D6-13 / E36.4 — ticket nhìn từ console vận hành nền tảng.
class PlatformTicket {
  const PlatformTicket({required this.ticket, required this.businessName});

  final Ticket ticket;
  final String businessName;

  factory PlatformTicket.fromJson(Map<String, dynamic> json) {
    return PlatformTicket(
      ticket: Ticket.fromJson(json['ticket'] as Map<String, dynamic>),
      businessName: json['businessName'] as String? ?? '—',
    );
  }
}

class PlatformTicketDetailData {
  const PlatformTicketDetailData({required this.ticket, required this.messages});

  final PlatformTicket ticket;
  final List<TicketMessage> messages;

  factory PlatformTicketDetailData.fromJson(Map<String, dynamic> json) {
    return PlatformTicketDetailData(
      ticket: PlatformTicket.fromJson(json['ticket'] as Map<String, dynamic>),
      messages: (json['messages'] as List<dynamic>? ?? const [])
          .map((e) => TicketMessage.fromJson(e as Map<String, dynamic>))
          .toList(),
    );
  }
}

class PlatformTicketStats {
  const PlatformTicketStats({this.total = 0, this.open = 0, this.overdue = 0, this.responseRate = 0});

  final int total;
  final int open;
  final int overdue;
  final double responseRate;

  factory PlatformTicketStats.fromJson(Map<String, dynamic>? json) {
    if (json == null) return const PlatformTicketStats();
    return PlatformTicketStats(
      total: (json['total'] as num?)?.toInt() ?? 0,
      open: (json['open'] as num?)?.toInt() ?? 0,
      overdue: (json['overdue'] as num?)?.toInt() ?? 0,
      responseRate: (json['responseRate'] as num?)?.toDouble() ?? 0,
    );
  }
}

class PlatformTicketApi {
  PlatformTicketApi(this.client);

  final ApiClient client;

  static dynamic _unwrap(dynamic json) {
    if (json is Map<String, dynamic> && json['data'] != null) return json['data'];
    return json;
  }

  Future<bool> access() async {
    final data = _unwrap(await client.get('/platform/support-tickets/access'));
    return data is Map<String, dynamic> && data['platformAdmin'] == true;
  }

  Future<List<PlatformTicket>> list({String? status, String? severity}) async {
    final params = <String, String>{};
    if (status != null && status.isNotEmpty) params['status'] = status;
    if (severity != null && severity.isNotEmpty) params['severity'] = severity;
    final query = params.isEmpty ? '' : '?${Uri(queryParameters: params).query}';
    final data = _unwrap(await client.get('/platform/support-tickets$query')) as List<dynamic>;
    return data.map((e) => PlatformTicket.fromJson(e as Map<String, dynamic>)).toList();
  }

  Future<PlatformTicketStats> stats() async {
    final data = _unwrap(await client.get('/platform/support-tickets/stats')) as Map<String, dynamic>;
    return PlatformTicketStats.fromJson(data);
  }

  Future<PlatformTicketDetailData> detail(String ticketId) async {
    final data = _unwrap(await client.get('/platform/support-tickets/$ticketId')) as Map<String, dynamic>;
    return PlatformTicketDetailData.fromJson(data);
  }

  Future<PlatformTicket> reply(String ticketId, String content) async {
    final data = _unwrap(await client.post('/platform/support-tickets/$ticketId/reply', {
      'content': content,
    })) as Map<String, dynamic>;
    return PlatformTicket.fromJson(data);
  }

  Future<PlatformTicket> setStatus(String ticketId, String status) async {
    final data = _unwrap(await client.post('/platform/support-tickets/$ticketId/status', {
      'status': status,
    })) as Map<String, dynamic>;
    return PlatformTicket.fromJson(data);
  }
}
