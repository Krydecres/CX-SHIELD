import 'package:flutter_test/flutter_test.dart';
import 'package:cx_shield/features/d2_11_social_review_image/social_review_api.dart';

void main() {
  group('social review SVG poster', () {
    test('exports square and story canvases with selected brand and review', () {
      final square = buildReviewSvg(quote: 'Dịch vụ rất tốt', author: 'Lan', brand: 'CX Shield', format: 'SQUARE', template: 'CLASSIC', color: '#123456');
      final story = buildReviewSvg(quote: 'Đẹp', author: 'Minh', brand: 'Nhà hàng', format: 'STORY', template: 'DARK', color: '#ABCDEF');
      expect(square, contains('width="1080" height="1080"'));
      expect(square, contains('Dịch vụ rất tốt'));
      expect(square, contains('CX Shield'));
      expect(story, contains('width="1080" height="1920"'));
      expect(story, contains('fill="#111827"'));
    });

    test('escapes review text before inserting it into the SVG', () {
      final svg = buildReviewSvg(quote: '<script>alert("x")</script> & tốt', author: 'Khách', brand: 'CX', format: 'SQUARE', template: 'MINIMAL', color: '#123456');
      expect(svg, contains('&lt;script&gt;'));
      expect(svg, isNot(contains('<script>')));
      expect(svg, contains('&amp;'));
    });
  });
}
