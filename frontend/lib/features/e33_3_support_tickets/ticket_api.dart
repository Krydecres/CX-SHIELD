import '../../core/api/api_client.dart';

class Ticket {
  const Ticket({
    required this.id,
    required this.title,
    required this.description,
    required this.status,
    required this.severity,
    required this.ticketType,
    required this.slaDueAt,
    this.firstResponseAt,
    this.resolvedAt,
    this.closedAt,
    this.createdAt,
    this.assignedTo,
    this.attachmentUrls = const [],
  });

  final String id;
  final String title;
  final String description;
  final String status;
  final String severity;
  final String ticketType;
  final DateTime? slaDueAt;
  final DateTime? firstResponseAt;
  final DateTime? resolvedAt;
  final DateTime? closedAt;
  final DateTime? createdAt;
  final String? assignedTo;
  final List<String> attachmentUrls;

  bool get overdue {
    final due = slaDueAt;
    if (due == null || List<String>.unmodifiable(['RESOLVED', 'CLOSED']).contains(status)) return false;
    return due.isBefore(DateTime.now().toUtc());
  }

  factory Ticket.fromJson(Map<String, dynamic> json) {
    return Ticket(
      id: json['id'] as String,
      title: json['title'] as String? ?? '',
      description: json['description'] as String? ?? '',
      status: json['status'] as String? ?? 'OPEN',
      severity: json['severity'] as String? ?? 'NORMAL',
      ticketType: json['ticketType'] as String? ?? 'OTHER',
      slaDueAt: json['slaDueAt'] == null ? null : DateTime.tryParse(json['slaDueAt'].toString()),
      firstResponseAt: json['firstResponseAt'] == null ? null : DateTime.tryParse(json['firstResponseAt'].toString()),
      resolvedAt: json['resolvedAt'] == null ? null : DateTime.tryParse(json['resolvedAt'].toString()),
      closedAt: json['closedAt'] == null ? null : DateTime.tryParse(json['closedAt'].toString()),
      createdAt: json['createdAt'] == null ? null : DateTime.tryParse(json['createdAt'].toString()),
      assignedTo: json['assignedTo'] as String?,
      attachmentUrls: (json['attachmentUrls'] as List<dynamic>? ?? const [])
          .map((e) => e.toString())
          .toList(),
    );
  }
}

class TicketMessage {
  const TicketMessage({required this.id, required this.content, required this.senderType, required this.sentAt});

  final String id;
  final String content;
  final String senderType;
  final DateTime? sentAt;

  factory TicketMessage.fromJson(Map<String, dynamic> json) {
    return TicketMessage(
      id: json['id'] as String,
      content: json['content'] as String? ?? '',
      senderType: json['senderType'] as String? ?? 'CUSTOMER',
      sentAt: json['sentAt'] == null ? null : DateTime.tryParse(json['sentAt'].toString()),
    );
  }
}

class TicketDetailData {
  const TicketDetailData({required this.ticket, required this.messages});

  final Ticket ticket;
  final List<TicketMessage> messages;

  factory TicketDetailData.fromJson(Map<String, dynamic> json) {
    return TicketDetailData(
      ticket: Ticket.fromJson(json['ticket'] as Map<String, dynamic>),
      messages: (json['messages'] as List<dynamic>? ?? const [])
          .map((e) => TicketMessage.fromJson(e as Map<String, dynamic>))
          .toList(),
    );
  }
}

class TicketStatsData {
  const TicketStatsData({this.total = 0, this.open = 0, this.overdue = 0, this.responseRate = 0});

  final int total;
  final int open;
  final int overdue;
  final double responseRate;

  factory TicketStatsData.fromJson(Map<String, dynamic>? json) {
    if (json == null) return const TicketStatsData();
    return TicketStatsData(
      total: (json['total'] as num?)?.toInt() ?? 0,
      open: (json['open'] as num?)?.toInt() ?? 0,
      overdue: (json['overdue'] as num?)?.toInt() ?? 0,
      responseRate: (json['responseRate'] as num?)?.toDouble() ?? 0,
    );
  }
}

class TicketApi {
  TicketApi(this.client);

  final ApiClient client;

  static dynamic _unwrap(dynamic json) {
    if (json is Map<String, dynamic> && json['data'] != null) return json['data'];
    return json;
  }

  Future<List<Ticket>> list(String businessId, {String? status}) async {
    final query = Uri(queryParameters: {
      'businessId': businessId,
      'status': ?status,
    }).query;
    final data = _unwrap(await client.get('/support-tickets?$query')) as List<dynamic>;
    return data.map((e) => Ticket.fromJson(e as Map<String, dynamic>)).toList();
  }

  Future<TicketStatsData> stats(String businessId) async {
    final data = _unwrap(await client.get('/support-tickets/stats?businessId=$businessId')) as Map<String, dynamic>;
    return TicketStatsData.fromJson(data);
  }

  Future<TicketDetailData> detail(String businessId, String ticketId) async {
    final data = _unwrap(await client.get('/support-tickets/$ticketId?businessId=$businessId')) as Map<String, dynamic>;
    return TicketDetailData.fromJson(data);
  }

  Future<Ticket> create(String businessId, Map<String, dynamic> body) async {
    final data = _unwrap(await client.post('/support-tickets', {'businessId': businessId, ...body})) as Map<String, dynamic>;
    return Ticket.fromJson(data);
  }

  Future<Ticket> reply(String businessId, String ticketId, String content) async {
    final data = _unwrap(await client.post('/support-tickets/$ticketId/reply?businessId=$businessId', {
      'content': content,
    })) as Map<String, dynamic>;
    return Ticket.fromJson(data);
  }

  Future<Ticket> setStatus(String businessId, String ticketId, String status) async {
    final data = _unwrap(await client.post('/support-tickets/$ticketId/status?businessId=$businessId', {
      'status': status,
    })) as Map<String, dynamic>;
    return Ticket.fromJson(data);
  }
}
