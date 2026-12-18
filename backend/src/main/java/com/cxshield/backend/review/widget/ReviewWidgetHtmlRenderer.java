package com.cxshield.backend.review.widget;

import java.time.format.DateTimeFormatter;
import java.util.Locale;

import org.springframework.stereotype.Component;
import org.springframework.web.util.HtmlUtils;

import com.cxshield.backend.review.widget.ReviewWidgetRepository.ReviewRow;
import com.cxshield.backend.review.widget.ReviewWidgetService.WidgetEmbedView;

@Component
public class ReviewWidgetHtmlRenderer {
	private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.forLanguageTag("vi-VN"));

	public String render(WidgetEmbedView widget) {
		String name = escape(widget.businessName());
		String layout = widget.layout() == null ? "CAROUSEL" : widget.layout().toUpperCase(Locale.ROOT);
		StringBuilder body = new StringBuilder();
		if ("BADGE".equals(layout)) {
			double average = widget.reviews().stream().map(ReviewRow::rating).filter(r -> r != null)
					.mapToInt(Integer::intValue).average().orElse(0);
			body.append("<section class=\"badge\"><strong>").append(name).append("</strong><span class=\"stars\">")
					.append(stars((int) Math.round(average))).append("</span><b>")
					.append(String.format(Locale.ROOT, "%.1f", average)).append(" / 5</b><small>")
					.append(widget.reviews().size()).append(" đánh giá phù hợp</small></section>");
		}
		else {
			String cssClass = switch (layout) {
				case "GRID" -> "grid";
				case "LIST" -> "list";
				default -> "carousel";
			};
			body.append("<header><strong>").append(name).append("</strong><span class=\"caption\">Đánh giá ")
					.append(widget.minRating()).append("–5 sao</span></header>");
			if (widget.reviews().isEmpty()) {
				body.append("<p class=\"empty\">Chưa có đánh giá phù hợp để hiển thị.</p>");
			}
			else {
				body.append("<div class=\"").append(cssClass).append("\">");
				for (ReviewRow review : widget.reviews()) {
					String author = review.reviewerName() == null || review.reviewerName().isBlank()
							? review.author() : review.reviewerName();
					body.append("<article class=\"review\"><div class=\"review-head\"><strong>")
							.append(escape(author == null || author.isBlank() ? "Khách hàng" : author))
							.append("</strong><span class=\"stars\">").append(stars(review.rating() == null ? 0 : review.rating()))
							.append("</span></div><p>").append(escape(review.content() == null ? "" : review.content()))
							.append("</p>");
					if (review.reviewTime() != null) body.append("<time>")
							.append(escape(DATE.format(review.reviewTime()))).append("</time>");
					body.append("</article>");
				}
				body.append("</div>");
			}
		}
		return "<!doctype html><html lang=\"vi\"><head><meta charset=\"utf-8\"><meta name=\"viewport\" content=\"width=device-width,initial-scale=1\"><style>"
				+ "*{box-sizing:border-box}body{margin:0;padding:12px;font:14px/1.5 system-ui,-apple-system,Segoe UI,sans-serif;color:#172033;background:transparent}"
				+ "header,.review-head{display:flex;align-items:center;justify-content:space-between;gap:12px}header{margin:0 2px 10px}.caption,time,small{color:#667085;font-size:12px}.stars{color:#f59e0b;letter-spacing:1px;white-space:nowrap}"
				+ ".carousel{display:flex;gap:12px;overflow-x:auto;padding:2px 2px 12px;scroll-snap-type:x mandatory}.carousel .review{min-width:min(82vw,320px);scroll-snap-align:start}"
				+ ".grid{display:grid;grid-template-columns:repeat(auto-fit,minmax(min(100%,240px),1fr));gap:12px}.list{display:grid;gap:10px}.review{border:1px solid #e4e7ec;border-radius:12px;background:#fff;padding:14px;box-shadow:0 1px 2px #1018280a}.review p{margin:8px 0;color:#344054;white-space:pre-wrap;overflow-wrap:anywhere}.empty{padding:18px;border-radius:12px;background:#f8fafc;color:#667085;text-align:center}.badge{display:inline-flex;align-items:center;gap:10px;flex-wrap:wrap;padding:12px 16px;border:1px solid #e4e7ec;border-radius:999px;background:#fff}.badge small{width:100%;margin-left:2px}</style></head><body>"
				+ body + "</body></html>";
	}

	private static String stars(int rating) {
		int safe = Math.max(0, Math.min(5, rating));
		return "★".repeat(safe) + "☆".repeat(5 - safe);
	}

	private static String escape(String value) {
		return HtmlUtils.htmlEscape(value == null ? "" : value);
	}
}
