package com.cxshield.backend.funnel;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.cxshield.backend.TestProperties;
import com.cxshield.backend.funnel.GooglePlacesClient.PlaceLookup.Result;

class GooglePlacesSampleTest {

	@TempDir
	Path dir;
	private String file;

	@BeforeEach
	void setUp() throws Exception {
		Path path = dir.resolve("places.json");
		Files.writeString(path, """
				{"place-1": {"name": "Quán A", "address": "Quy Nhơn", "rating": 4.6, "reviewCount": 120}}
				""");
		file = path.toString();
	}

	@Test
	void readsSampleWhenNoApiKey() {
		GooglePlacesClient client = new GooglePlacesClient(TestProperties.create(""));
		client.setSampleFile(file);

		assertThat(client.isSample()).isTrue();
		assertThat(client.lookup("place-1").name()).isEqualTo("Quán A");
		assertThat(client.lookupStats("place-1").orElseThrow().reviewCount()).isEqualTo(120);
		assertThat(client.lookup("khac").result()).isEqualTo(Result.NOT_CONFIGURED);
		assertThat(client.lookupStats("khac")).isEmpty();
	}

	@Test
	void realKeyIgnoresSampleFile() {
		GooglePlacesClient client = new GooglePlacesClient(TestProperties.create("khoa-that"));
		client.setSampleFile(file);

		assertThat(client.isSample()).isFalse();
		assertThat(client.isEnabled()).isTrue();
	}

	@Test
	void disabledByDefaultAndWhenFileIsMissing() {
		GooglePlacesClient client = new GooglePlacesClient(TestProperties.create(""));
		client.setSampleFile("");
		assertThat(client.isEnabled()).isFalse();
		client.setSampleFile(dir.resolve("khong-co.json").toString());
		assertThat(client.isEnabled()).isFalse();
	}

}
