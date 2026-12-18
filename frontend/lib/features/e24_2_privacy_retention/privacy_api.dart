import '../../core/api/api_client.dart';

class PrivacyApi {
  PrivacyApi(this.client);
  final ApiClient client;
  String _base(String businessId) => '/businesses/$businessId/privacy';
  Future<Map<String, dynamic>> settings(String id) async => Map<String, dynamic>.from(await client.get('${_base(id)}/settings') as Map);
  Future<Map<String, dynamic>> saveSettings(String id, Map<String, dynamic> value) async => Map<String, dynamic>.from(await client.put('${_base(id)}/settings', value) as Map);
  Future<List<Map<String, dynamic>>> policies(String id) async => (await client.get('${_base(id)}/policies') as List).map((e) => Map<String, dynamic>.from(e as Map)).toList();
  Future<Map<String, dynamic>> savePolicy(String id, Map<String, dynamic> value) async => Map<String, dynamic>.from(await client.put('${_base(id)}/policies', value) as Map);
  Future<List<Map<String, dynamic>>> requests(String id) async => (await client.get('${_base(id)}/requests') as List).map((e) => Map<String, dynamic>.from(e as Map)).toList();
  Future<List<Map<String, dynamic>>> customers(String id) async => (await client.get('${_base(id)}/customers') as List).map((e) => Map<String, dynamic>.from(e as Map)).toList();
  Future<Map<String, dynamic>> createRequest(String id, String type, String customerId) async => Map<String, dynamic>.from(await client.post('${_base(id)}/requests', {'type': type, 'customerId':customerId,'channel': 'STAFF'}) as Map);
  Future<Map<String, dynamic>> updateRequest(String id, String requestId, String status) async => Map<String, dynamic>.from(await client.put('${_base(id)}/requests/$requestId', {'status': status}) as Map);
  Future<Map<String, dynamic>> preview(String id) async => Map<String, dynamic>.from(await client.get('${_base(id)}/retention/preview') as Map);
}
