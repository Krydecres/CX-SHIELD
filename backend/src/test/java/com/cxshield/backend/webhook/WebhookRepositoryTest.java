package com.cxshield.backend.webhook;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;

import com.cxshield.backend.db.Db;

class WebhookRepositoryTest {

	private static final Db.Session SERVICE = Db.Session.SERVICE;

	private Db db;
	private WebhookRepository repository;

	@BeforeEach
	void setUp() {
		db = mock(Db.class);
		when(db.service()).thenReturn(SERVICE);
		repository = new WebhookRepository(db);
	}

	@Test
	void deleteWebhook_hardDeletesDeliveriesThenWebhookWithinTenant() {
		UUID businessId = UUID.randomUUID();
		UUID branchId = UUID.randomUUID();
		UUID webhookId = UUID.randomUUID();

		repository.deleteWebhook(businessId, branchId, webhookId);

		ArgumentCaptor<String> deliverySql = ArgumentCaptor.forClass(String.class);
		ArgumentCaptor<String> webhookSql = ArgumentCaptor.forClass(String.class);

		InOrder order = inOrder(db);
		order.verify(db).update(eq(SERVICE), deliverySql.capture(), eq(webhookId), eq(webhookId), eq(businessId),
				eq(branchId));
		order.verify(db).update(eq(SERVICE), webhookSql.capture(), eq(webhookId), eq(businessId), eq(branchId));

		assertThat(deliverySql.getValue().toLowerCase())
				.contains("delete from webhook_deliveries")
				.contains("from webhooks")
				.doesNotContain("is_active");
		assertThat(webhookSql.getValue().toLowerCase())
				.contains("delete from webhooks")
				.contains("business_id = ?")
				.contains("branch_id = ?")
				.doesNotContain("is_active");
	}

}
