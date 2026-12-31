import 'package:flutter_test/flutter_test.dart';
import 'package:cx_shield/app/router.dart';
import 'package:cx_shield/core/session/session_controller.dart';
import 'package:cx_shield/features/w2_09_public_reputation/public_reputation_api.dart';

void main() {
  test('public profile decodes summary, testimonials and social quote cards', () {
    final profile = PublicReputationProfile.fromJson({
      'slug': 'maison-coffee',
      'brandName': 'Maison Coffee',
      'displayName': 'Maison Coffee & Bistro',
      'primaryColor': '#123456',
      'averageRating': 4.8,
      'reviewCount': 25,
      'googleReviewUrl': 'https://maps.google.com/?cid=123',
      'testimonials': [{'author': 'Lan', 'quote': 'Rất tốt', 'rating': 5}],
      'socialPosts': [{'author': 'Minh', 'quote': 'Tuyệt vời', 'format': 'STORY'}],
    });
    expect(profile.name, 'Maison Coffee & Bistro');
    expect(profile.averageRating, 4.8);
    expect(profile.reviewCount, 25);
    expect(profile.testimonials.single.quote, 'Rất tốt');
    expect(profile.socialPosts.single.format, 'STORY');
  });

  test('public reputation link is available while signed out or initializing', () {
    final uri = Uri.parse('https://cxshield.example/reputation/maison-coffee');
    expect(sessionRedirect(SessionStatus.signedOut, false, uri), isNull);
    expect(sessionRedirect(SessionStatus.initializing, false, uri), isNull);
  });
}
