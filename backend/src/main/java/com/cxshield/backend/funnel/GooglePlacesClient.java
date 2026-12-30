package com.cxshield.backend.funnel;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import com.cxshield.backend.config.CxShieldProperties;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * Tra cứu địa điểm bằng Google Places API (New). Chỉ hoạt động khi có GOOGLE_PLACES_API_KEY.
 */
@Component
public class GooglePlacesClient {

	private static final Logger log = LoggerFactory.getLogger(GooglePlacesClient.class);

	private final RestClient restClient;
	private final CxShieldProperties.Google google;
	private Map<String, SamplePlace> samples = Map.of();

	@Autowired
	public GooglePlacesClient(CxShieldProperties properties) {
		this(properties, RestClient.builder());
	}

	GooglePlacesClient(CxShieldProperties properties, RestClient.Builder builder) {
		this.google = properties.google();
		this.restClient = builder.baseUrl("https://places.googleapis.com/v1").build();
	}

	/**
	 * Chế độ dữ liệu mẫu cho demo khi không có GOOGLE_PLACES_API_KEY: đọc tên, địa chỉ, điểm sao từ file JSON do
	 * nhóm tự nhập ({@code GOOGLE_PLACES_SAMPLE_FILE}). Có khoá thật thì luôn dùng Google, bỏ qua file này.
	 */
	@Value("${cxshield.google.places-sample-file:}")
	void setSampleFile(String path) {
		if (path == null || path.isBlank() || liveEnabled()) {
			return;
		}
		try {
			samples = JsonMapper.builder().build().readValue(Files.readString(Path.of(path.trim())),
					new TypeReference<Map<String, SamplePlace>>() {
					});
			log.warn("Google Places đang dùng DỮ LIỆU MẪU ({} địa điểm) từ {}, không gọi Google.", samples.size(), path);
		}
		catch (IOException | JacksonException ex) {
			log.warn("Không đọc được file dữ liệu mẫu Google Places {}: {}", path, ex.getMessage());
		}
	}

	private boolean liveEnabled() {
		return google != null && google.placesEnabled();
	}

	/** Đang trả dữ liệu mẫu thay vì dữ liệu từ Google. */
	public boolean isSample() {
		return !liveEnabled() && !samples.isEmpty();
	}

	public boolean isEnabled() {
		return liveEnabled() || isSample();
	}

	public PlaceLookup lookup(String placeId) {
		if (!isEnabled()) {
			return PlaceLookup.notConfigured();
		}
		if (isSample()) {
			SamplePlace sample = samples.get(placeId);
			return sample == null ? PlaceLookup.notConfigured() : PlaceLookup.found(sample.name(), sample.address());
		}
		try {
			return restClient.get()
				.uri(builder -> builder.path("/places/{placeId}").queryParam("languageCode", "vi").build(placeId))
				.header("X-Goog-Api-Key", google.placesApiKey())
				.header("X-Goog-FieldMask", "id,displayName,formattedAddress")
				.exchange((request, response) -> {
					HttpStatus status = HttpStatus.resolve(response.getStatusCode().value());
					if (response.getStatusCode().is2xxSuccessful()) {
						PlaceResponse place = response.bodyTo(PlaceResponse.class);
						return place == null ? PlaceLookup.unavailable()
								: PlaceLookup.found(place.displayName() == null ? null : place.displayName().text(),
										place.formattedAddress());
					}
					if (status == HttpStatus.NOT_FOUND || status == HttpStatus.BAD_REQUEST) {
						return PlaceLookup.notFound();
					}
					log.warn("Google Places API trả về HTTP {}", response.getStatusCode().value());
					return PlaceLookup.unavailable();
				});
		}
		catch (RestClientException ex) {
			log.warn("Không gọi được Google Places API: {}", ex.getMessage());
			return PlaceLookup.unavailable();
		}
	}

	/**
	 * Số đánh giá và điểm sao hiện tại của địa điểm, dùng cho Dashboard (E3.1). Rỗng khi Google không trả dữ liệu.
	 */
	public Optional<PlaceStats> lookupStats(String placeId) {
		if (!isEnabled()) {
			return Optional.empty();
		}
		if (isSample()) {
			return Optional.ofNullable(samples.get(placeId))
				.filter(sample -> sample.reviewCount() != null)
				.map(sample -> new PlaceStats(sample.reviewCount(), sample.rating()));
		}
		try {
			PlaceStatsResponse response = restClient.get()
				.uri("/places/{placeId}", placeId)
				.header("X-Goog-Api-Key", google.placesApiKey())
				.header("X-Goog-FieldMask", "rating,userRatingCount")
				.retrieve()
				.body(PlaceStatsResponse.class);
			if (response == null || response.userRatingCount() == null) {
				return Optional.empty();
			}
			return Optional.of(new PlaceStats(response.userRatingCount(), response.rating()));
		}
		catch (RestClientException ex) {
			log.warn("Không đọc được số liệu Google Places: {}", ex.getClass().getSimpleName());
			return Optional.empty();
		}
	}

	/** Một địa điểm trong file dữ liệu mẫu. */
	@JsonIgnoreProperties(ignoreUnknown = true)
	record SamplePlace(String name, String address, Double rating, Integer reviewCount) {
	}

	public record PlaceStats(int reviewCount, Double rating) {
	}

	public record PlaceLookup(Result result, String name, String address) {

		public enum Result {
			FOUND, NOT_FOUND, UNAVAILABLE, NOT_CONFIGURED
		}

		static PlaceLookup found(String name, String address) {
			return new PlaceLookup(Result.FOUND, name, address);
		}

		static PlaceLookup notFound() {
			return new PlaceLookup(Result.NOT_FOUND, null, null);
		}

		static PlaceLookup unavailable() {
			return new PlaceLookup(Result.UNAVAILABLE, null, null);
		}

		static PlaceLookup notConfigured() {
			return new PlaceLookup(Result.NOT_CONFIGURED, null, null);
		}

	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	record PlaceResponse(String id, LocalizedText displayName, String formattedAddress) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	record LocalizedText(String text, String languageCode) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	record PlaceStatsResponse(Double rating, Integer userRatingCount) {
	}

}
