import '../../core/api/api_client.dart';

class HelpArticle {
  const HelpArticle({
    required this.id,
    required this.slug,
    required this.title,
    required this.category,
    this.bodyMarkdown,
    this.content,
    this.industry,
    this.screenCode,
    this.published = true,
    this.videoUrl,
    this.videoTitle,
  });

  final String id;
  final String slug;
  final String title;
  final String category;
  final String? bodyMarkdown;
  final String? content;
  final String? industry;
  final String? screenCode;
  final bool published;
  final String? videoUrl;
  final String? videoTitle;

  factory HelpArticle.fromJson(Map<String, dynamic> json) {
    return HelpArticle(
      id: json['id'] as String,
      slug: json['slug'] as String,
      title: json['title'] as String,
      category: json['category'] as String? ?? 'Chung',
      bodyMarkdown: json['bodyMarkdown'] as String?,
      content: json['content'] as String?,
      industry: json['industry'] as String?,
      screenCode: json['screenCode'] as String?,
      published: json['published'] as bool? ?? true,
      videoUrl: json['videoUrl'] as String?,
      videoTitle: json['videoTitle'] as String?,
    );
  }
}

class HelpCenterApi {
  HelpCenterApi(this.client);

  final ApiClient client;

  static dynamic _unwrap(dynamic json) {
    if (json is Map<String, dynamic> && json['data'] != null) return json['data'];
    return json;
  }

  Future<List<HelpArticle>> search({String? query, String? category, String? industry, String? screenCode}) async {
    final params = Uri(queryParameters: {
      if (query != null && query.isNotEmpty) 'query': query,
      if (category != null && category.isNotEmpty) 'category': category,
      if (industry != null && industry.isNotEmpty) 'industry': industry,
      if (screenCode != null && screenCode.isNotEmpty) 'screenCode': screenCode,
    }).query;
    final data = _unwrap(await client.get('/public/help/articles?$params')) as List<dynamic>;
    return data.map((e) => HelpArticle.fromJson(e as Map<String, dynamic>)).toList();
  }

  Future<List<String>> categories() async {
    final data = _unwrap(await client.get('/public/help/categories')) as List<dynamic>;
    return data.map((e) => e.toString()).toList();
  }

  Future<HelpArticle> detail(String slug) async {
    final data = _unwrap(await client.get('/public/help/articles/$slug')) as Map<String, dynamic>;
    return HelpArticle.fromJson(data);
  }

  Future<HelpArticle> create(Map<String, dynamic> body) async {
    final data = _unwrap(await client.post('/help/articles', body)) as Map<String, dynamic>;
    return HelpArticle.fromJson(data);
  }
}
