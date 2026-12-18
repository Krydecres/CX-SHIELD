package com.cxshield.backend.review.widget;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.OffsetDateTime;
import java.util.List;

import org.junit.jupiter.api.Test;

class ReviewWidgetHtmlRendererTest {
	@Test
	void escapesUntrustedReviewTextAndRendersSelectedLayout() {
		var review = new ReviewWidgetRepository.ReviewRow("<img src=x>", null, 5,
				"<script>alert(1)</script> & cảm ơn", OffsetDateTime.parse("2026-12-10T10:00:00Z"));
		var view = new ReviewWidgetService.WidgetEmbedView("<b>Nhà hàng</b>", "GRID", 4, List.of(review));

		String html = new ReviewWidgetHtmlRenderer().render(view);

		assertThat(html).contains("class=\"grid\"")
				.contains("&lt;script&gt;alert(1)&lt;/script&gt;")
				.contains("&lt;img src=x&gt;")
				.doesNotContain("<script>alert(1)</script>")
				.doesNotContain("<img src=x>");
	}
}
