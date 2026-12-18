package com.cxshield.backend.pos;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.cxshield.backend.pos.PosPayloadMapper.ExtractResult;
import com.cxshield.backend.pos.PosPayloadMapper.PosInvoice;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

class PosPayloadMapperTest {

	private static final ObjectMapper JSON = new ObjectMapper();
	private static final Instant NOW = Instant.parse("2026-12-17T03:00:00Z");

	@Test
	void readsKiotVietWebhookAndSkipsCancelledInvoice() throws Exception {
		JsonNode payload = JSON.readTree("""
				{"Id":"evt-1","Attempt":1,"Notifications":[{"Action":"invoice.update.500123","Data":[
				  {"Id":9001,"Code":"HD000101","PurchaseDate":"2026-12-17T09:15:00.1230000","BranchId":15,
				   "CustomerName":"Anh Minh","TotalPayment":250000.0,"Status":1,
				   "InvoiceDelivery":{"ContactNumber":"+84 912 345 678"}},
				  {"Id":9002,"Code":"HD000102","PurchaseDate":"2026-12-17T09:20:00","TotalPayment":90000,"Status":2}
				]}]}
				""");

		ExtractResult result = PosPayloadMapper.extract(payload, PosProvider.KIOTVIET.defaultMapping(), NOW);

		assertThat(result.invoices()).hasSize(1);
		PosInvoice invoice = result.invoices().get(0);
		assertThat(invoice.invoiceCode()).isEqualTo("HD000101");
		assertThat(invoice.externalId()).isEqualTo("9001");
		assertThat(invoice.amount()).isEqualTo(250_000);
		assertThat(invoice.customerPhone()).isEqualTo("0912345678");
		assertThat(invoice.customerName()).isEqualTo("Anh Minh");
		assertThat(invoice.externalBranchId()).isEqualTo("15");
		// Giờ KiotViet không kèm múi giờ được hiểu là giờ Việt Nam (UTC+7).
		assertThat(invoice.paidAt()).isEqualTo(Instant.parse("2026-12-17T02:15:00.123Z"));
		assertThat(result.skipped()).singleElement().asString().contains("HD000102", "đã huỷ");
	}

	@Test
	void readsKiotVietApiItemWithCamelCaseKeys() throws Exception {
		JsonNode item = JSON.readTree("""
				{"id":77,"code":"HD9","purchaseDate":"2026-12-16T20:00:00","totalPayment":120000,"status":1,
				 "branchId":3,"customerName":"Chị Lan","invoiceDelivery":{"contactNumber":"0987654321"}}
				""");
		Map<String, String> mapping = PosProvider.KIOTVIET.defaultMapping();
		mapping.put("items", "");

		ExtractResult result = PosPayloadMapper.extract(item, mapping, NOW);

		assertThat(result.invoices()).singleElement().satisfies(invoice -> {
			assertThat(invoice.invoiceCode()).isEqualTo("HD9");
			assertThat(invoice.amount()).isEqualTo(120_000);
			assertThat(invoice.customerPhone()).isEqualTo("0987654321");
		});
	}

	@Test
	void standardFormatUsesMappingAndLeavesMissingTimeNull() throws Exception {
		JsonNode payload = JSON.readTree("""
				{"invoice_code":"POS-1","amount":"1,500,000","table_code":"B12","customer_phone":"0901 234 567"}
				""");

		ExtractResult result = PosPayloadMapper.extract(payload, PosProvider.OTHER.defaultMapping(), NOW);

		assertThat(result.invoices()).singleElement().satisfies(invoice -> {
			assertThat(invoice.amount()).isEqualTo(1_500_000);
			assertThat(invoice.tableCode()).isEqualTo("B12");
			assertThat(invoice.customerPhone()).isEqualTo("0901234567");
			assertThat(invoice.paidAt()).isNull();
		});
	}

	@Test
	void skipsRowsWithoutCodeOrWithInvalidAmount() throws Exception {
		JsonNode payload = JSON.readTree("""
				[{"amount":1000},{"invoice_code":"X1","amount":"abc"},{"invoice_code":"X2","amount":-5}]
				""");

		ExtractResult result = PosPayloadMapper.extract(payload, PosProvider.OTHER.defaultMapping(), NOW);

		assertThat(result.invoices()).isEmpty();
		assertThat(result.skipped()).hasSize(3);
	}

	@Test
	void sapoTreatsAnyCancelledAtValueAsCancelled() throws Exception {
		JsonNode payload = JSON.readTree("""
				{"id":5,"name":"#1005","total_price":"80000.00","processed_at":"2026-12-17T08:00:00+07:00",
				 "cancelled_at":"2026-12-17T08:05:00+07:00"}
				""");

		ExtractResult result = PosPayloadMapper.extract(payload, PosProvider.SAPO.defaultMapping(), NOW);

		assertThat(result.invoices()).isEmpty();
		assertThat(result.skipped()).singleElement().asString().contains("#1005");
	}

	@Test
	void parsesEpochAndRejectsInvalidPhones() {
		assertThat(PosPayloadMapper.parseInstant("2026-12-17T10:00:00Z")).isEqualTo(Instant.parse("2026-12-17T10:00:00Z"));
		assertThat(PosPayloadMapper.parseInstant("not-a-date")).isNull();
		assertThat(PosPayloadMapper.normalizePhone("84912345678")).isEqualTo("0912345678");
		assertThat(PosPayloadMapper.normalizePhone("12345")).isNull();
		assertThat(PosPayloadMapper.normalizePhone(null)).isNull();
	}

	@Test
	void resolvesIndexedArrayPath() throws Exception {
		JsonNode payload = JSON.readTree("""
				{"Data":[{"RefNo":"A"},{"RefNo":"B"}]}
				""");

		assertThat(PosPayloadMapper.resolve(payload, "Data[1].RefNo")).singleElement()
				.extracting(JsonNode::asText).isEqualTo("B");
		assertThat(PosPayloadMapper.resolve(payload, "Data[x]")).isEmpty();
	}

}
