package com.cxshield.backend.account;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Set;
import java.util.stream.Collectors;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.cxshield.backend.account.dto.AccountDtos.SaveBranchRequest;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;

class SaveBranchRequestValidationTest {

	private static ValidatorFactory factory;
	private static Validator validator;

	@BeforeAll
	static void createValidator() {
		factory = Validation.buildDefaultValidatorFactory();
		validator = factory.getValidator();
	}

	@AfterAll
	static void closeValidator() {
		factory.close();
	}

	@Test
	void acceptsValidRequestWithOptionalFields() {
		SaveBranchRequest request = new SaveBranchRequest("CN02", "Chi nhánh Quận 3", "10 Võ Văn Tần, Q3",
				"0901234567", "ACTIVE");

		assertThat(invalidFields(request)).isEmpty();
	}

	@Test
	void acceptsRequiredFieldsOnly() {
		SaveBranchRequest request = new SaveBranchRequest("cn-q1", "Chi nhánh Quận 1", null, null, null);

		assertThat(invalidFields(request)).isEmpty();
	}

	@Test
	void requiresCodeAndName() {
		SaveBranchRequest request = new SaveBranchRequest(" ", "", null, null, null);

		assertThat(invalidFields(request)).containsExactlyInAnyOrder("code", "name");
	}

	@ParameterizedTest
	@ValueSource(strings = { "A", "CN 01", "CN@01", "ChiNhánh1" })
	void rejectsInvalidBranchCode(String code) {
		SaveBranchRequest request = new SaveBranchRequest(code, "Chi nhánh Quận 1", null, null, null);

		assertThat(invalidFields(request)).containsExactly("code");
	}

	@ParameterizedTest
	@ValueSource(strings = { "CN01", "cn-q1", "CN_Q3_02", " 01 " })
	void acceptsValidBranchCode(String code) {
		SaveBranchRequest request = new SaveBranchRequest(code, "Chi nhánh Quận 1", null, null, null);

		assertThat(invalidFields(request)).isEmpty();
	}

	@Test
	void rejectsTooLongCodeNameAndAddress() {
		SaveBranchRequest request = new SaveBranchRequest("A".repeat(33), "B".repeat(121), "C".repeat(301), null, null);

		assertThat(invalidFields(request)).containsExactlyInAnyOrder("code", "name", "address");
	}

	@ParameterizedTest
	@ValueSource(strings = { "0901234567", "02838221122", "+84901234567", "" })
	void acceptsValidHotlineOrBlank(String hotline) {
		SaveBranchRequest request = new SaveBranchRequest("CN01", "Chi nhánh Quận 1", null, hotline, null);

		assertThat(invalidFields(request)).isEmpty();
	}

	@ParameterizedTest
	@ValueSource(strings = { "12345", "090123456", "0901abc567", "84901234567" })
	void rejectsInvalidHotline(String hotline) {
		SaveBranchRequest request = new SaveBranchRequest("CN01", "Chi nhánh Quận 1", null, hotline, null);

		assertThat(invalidFields(request)).containsExactly("hotline");
	}

	@ParameterizedTest
	@ValueSource(strings = { "ACTIVE", "INACTIVE", "CLOSED", "" })
	void acceptsValidStatuses(String status) {
		SaveBranchRequest request = new SaveBranchRequest("CN01", "Chi nhánh Quận 1", null, null, status);

		assertThat(invalidFields(request)).isEmpty();
	}

	@ParameterizedTest
	@ValueSource(strings = { "DELETED", "active", "PENDING" })
	void rejectsInvalidStatus(String status) {
		SaveBranchRequest request = new SaveBranchRequest("CN01", "Chi nhánh Quận 1", null, null, status);

		assertThat(invalidFields(request)).containsExactly("status");
	}

	private Set<String> invalidFields(SaveBranchRequest request) {
		return validator.validate(request)
			.stream()
			.map(violation -> violation.getPropertyPath().toString())
			.collect(Collectors.toSet());
	}

}
