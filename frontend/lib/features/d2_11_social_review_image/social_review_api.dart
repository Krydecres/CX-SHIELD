import '../../core/api/api_client.dart';

class FiveStarReview {
  const FiveStarReview({required this.id, required this.author, required this.content, this.reviewTime});
  factory FiveStarReview.fromJson(Map<String, dynamic> json) => FiveStarReview(
        id: json['id'] as String? ?? '',
        author: json['author'] as String? ?? 'Khách hàng',
        content: json['content'] as String? ?? '',
        reviewTime: json['reviewTime'] as String?,
      );
  final String id;
  final String author;
  final String content;
  final String? reviewTime;
}

class SocialReviewPost {
  const SocialReviewPost({required this.id, required this.quote, required this.format, required this.template, this.imageSvg = ''});
  factory SocialReviewPost.fromJson(Map<String, dynamic> json) => SocialReviewPost(
        id: json['id'] as String? ?? '',
        quote: json['quote'] as String? ?? '',
        format: json['format'] as String? ?? 'SQUARE',
        template: json['template'] as String? ?? 'CLASSIC',
        imageSvg: json['imageSvg'] as String? ?? '',
      );
  final String id;
  final String quote;
  final String format;
  final String template;
  final String imageSvg;
}

class SocialReviewApi {
  SocialReviewApi(this.client);
  final ApiClient client;
  dynamic _data(dynamic value) => value is Map<String, dynamic> ? value['data'] ?? value : value;

  Future<List<FiveStarReview>> reviews(String branchId) async {
    final result = _data(await client.get('/social-review-posts/reviews?branchId=$branchId')) as List<dynamic>? ?? const [];
    return result.map((e) => FiveStarReview.fromJson(e as Map<String, dynamic>)).toList();
  }
  Future<List<SocialReviewPost>> posts(String branchId) async {
    final result = _data(await client.get('/social-review-posts?branchId=$branchId')) as List<dynamic>? ?? const [];
    return result.map((e) => SocialReviewPost.fromJson(e as Map<String, dynamic>)).toList();
  }
  Future<SocialReviewPost> create({required String branchId, required String reviewId, required String format,
      required String template, required String quote, required String? logoUrl, required String imageSvg}) async {
    final result = _data(await client.post('/social-review-posts?branchId=$branchId', {
      'reviewId': reviewId, 'format': format, 'template': template, 'quote': quote,
      'logoUrl': logoUrl, 'imageSvg': imageSvg,
    })) as Map<String, dynamic>;
    return SocialReviewPost.fromJson(result);
  }
  Future<void> delete(String branchId, String id) async => client.delete('/social-review-posts/$id?branchId=$branchId');
}

String _xml(String text) => text.replaceAll('&', '&amp;').replaceAll('<', '&lt;').replaceAll('>', '&gt;').replaceAll('"', '&quot;').replaceAll("'", '&apos;');

String buildReviewSvg({required String quote, required String author, required String brand, required String format,
    required String template, required String color, String? logoUrl}) {
  final story = format == 'STORY';
  final w = 1080, h = story ? 1920 : 1080;
  final bg = template == 'DARK' ? '#111827' : template == 'MINIMAL' ? '#FFFFFF' : '#F4F7FB';
  final fg = template == 'DARK' ? '#FFFFFF' : '#172033';
  final muted = template == 'DARK' ? '#D1D5DB' : '#596579';
  final safeQuote = _xml(quote.trim());
  final lines = <String>[];
  var line = '';
  for (final word in safeQuote.split(RegExp(r'\s+'))) {
    final next = line.isEmpty ? word : '$line $word';
    if (next.length > (story ? 27 : 38) && line.isNotEmpty) { lines.add(line); line = word; } else { line = next; }
  }
  if (line.isNotEmpty) lines.add(line);
  final visible = lines.take(story ? 12 : 7).toList();
  final start = story ? 800 : 465;
  final quoteSvg = visible.asMap().entries.map((e) => '<text x="${w / 2}" y="${start + e.key * (story ? 72 : 59)}" text-anchor="middle" font-family="Arial,sans-serif" font-size="${story ? 48 : 44}" fill="$fg">${e.value}</text>').join();
  final logo = logoUrl == null || logoUrl.isEmpty ? '' : '<image href="${_xml(logoUrl)}" x="${w / 2 - 55}" y="${story ? 270 : 150}" width="110" height="110" preserveAspectRatio="xMidYMid meet"/>';
  return '<svg xmlns="http://www.w3.org/2000/svg" width="$w" height="$h" viewBox="0 0 $w $h"><rect width="100%" height="100%" fill="$bg"/><rect x="38" y="38" width="1004" height="${h - 76}" rx="40" fill="none" stroke="$color" stroke-width="5"/><circle cx="${w / 2}" cy="${story ? 520 : 285}" r="68" fill="$color"/><text x="${w / 2}" y="${story ? 545 : 310}" text-anchor="middle" font-family="Arial" font-size="72" fill="#FFFFFF">★</text>$logo<text x="${w / 2}" y="${story ? 690 : 405}" text-anchor="middle" font-family="Arial,sans-serif" font-size="31" letter-spacing="8" fill="$muted">ĐÁNH GIÁ 5 SAO</text>$quoteSvg<text x="${w / 2}" y="${story ? 1530 : 850}" text-anchor="middle" font-family="Arial,sans-serif" font-size="34" font-weight="bold" fill="$fg">— ${_xml(author)} —</text><text x="${w / 2}" y="${story ? 1635 : 935}" text-anchor="middle" font-family="Arial,sans-serif" font-size="32" fill="$color">${_xml(brand)}</text></svg>';
}
