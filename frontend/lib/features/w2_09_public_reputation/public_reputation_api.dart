import '../../core/api/api_client.dart';

class ReputationReview {
  const ReputationReview({required this.author, required this.quote, required this.rating, this.reviewTime});
  factory ReputationReview.fromJson(Map<String, dynamic> json) => ReputationReview(
        author: json['author'] as String? ?? 'Khách hàng',
        quote: json['quote'] as String? ?? '',
        rating: (json['rating'] as num?)?.toInt() ?? 5,
        reviewTime: json['reviewTime'] as String?,
      );
  final String author, quote;
  final int rating;
  final String? reviewTime;
}

class ReputationPost {
  const ReputationPost({required this.quote, required this.author, required this.format});
  factory ReputationPost.fromJson(Map<String, dynamic> json) => ReputationPost(
        quote: json['quote'] as String? ?? '',
        author: json['author'] as String? ?? 'Khách hàng',
        format: json['format'] as String? ?? 'SQUARE',
      );
  final String quote, author, format;
}

class PublicReputationProfile {
  const PublicReputationProfile({required this.slug, required this.name, required this.brandName,
    required this.averageRating, required this.reviewCount, required this.primaryColor,
    required this.testimonials, required this.socialPosts, this.industry, this.logoUrl, this.googleReviewUrl});
  factory PublicReputationProfile.fromJson(Map<String, dynamic> json) => PublicReputationProfile(
        slug: json['slug'] as String? ?? '',
        name: json['displayName'] as String? ?? json['brandName'] as String? ?? 'Cơ sở kinh doanh',
        brandName: json['brandName'] as String? ?? '',
        industry: json['industry'] as String?,
        logoUrl: json['logoUrl'] as String?,
        primaryColor: json['primaryColor'] as String? ?? '#1E40AF',
        averageRating: (json['averageRating'] as num?)?.toDouble() ?? 0,
        reviewCount: (json['reviewCount'] as num?)?.toInt() ?? 0,
        googleReviewUrl: json['googleReviewUrl'] as String?,
        testimonials: (json['testimonials'] as List<dynamic>? ?? const []).map((v) => ReputationReview.fromJson(v as Map<String, dynamic>)).toList(),
        socialPosts: (json['socialPosts'] as List<dynamic>? ?? const []).map((v) => ReputationPost.fromJson(v as Map<String, dynamic>)).toList(),
      );
  final String slug, name, brandName, primaryColor;
  final String? industry, logoUrl, googleReviewUrl;
  final double averageRating;
  final int reviewCount;
  final List<ReputationReview> testimonials;
  final List<ReputationPost> socialPosts;
}

class PublicReputationApi {
  PublicReputationApi(this.client);
  final ApiClient client;
  Future<PublicReputationProfile> load(String slug) async {
    final value = await client.get('/public/reputation/${Uri.encodeComponent(slug)}') as Map<String, dynamic>;
    final data = value['data'] as Map<String, dynamic>? ?? value;
    return PublicReputationProfile.fromJson(data);
  }
}
