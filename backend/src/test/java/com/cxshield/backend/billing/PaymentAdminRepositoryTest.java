package com.cxshield.backend.billing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;

import com.cxshield.backend.db.Db;

class PaymentAdminRepositoryTest {

	@Test
	void confirmSuccessCallsAtomicActivationFunctionWithGatewayDetails() {
		Db db = mock(Db.class);
		when(db.service()).thenReturn(Db.Session.SERVICE);
		PaymentAdminRepository repository = new PaymentAdminRepository(db);
		when(db.value(eq(Db.Session.SERVICE), eq(String.class), anyString(), eq("CXTEST123"), eq("GATEWAY-456"),
				eq("00"))).thenReturn("CONFIRMED");

		String result = repository.confirmSuccess("CXTEST123", "GATEWAY-456", "00");

		assertThat(result).isEqualTo("CONFIRMED");
		verify(db).value(eq(Db.Session.SERVICE), eq(String.class), contains("confirm_payment_success("),
				eq("CXTEST123"), eq("GATEWAY-456"), eq("00"));
	}

}
