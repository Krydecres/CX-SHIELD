package com.cxshield.backend.pos;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

import com.cxshield.backend.common.ApiException;

/**
 * Phần mềm POS hỗ trợ kết nối (E10.1). Mỗi POS có bảng ánh xạ trường mặc định để đọc hoá đơn từ webhook;
 * chủ cơ sở sửa được bảng này trên màn D5-08 nên không phụ thuộc cứng vào định dạng của một POS.
 */
public enum PosProvider {

	/** KiotViet: có API thật (kéo hoá đơn, đăng ký webhook invoice.update). */
	KIOTVIET("KiotViet", true, mapping("Notifications[*].Data[*]", "Code", "Id", "PurchaseDate", "TotalPayment", "",
			"InvoiceDelivery.ContactNumber", "CustomerName", "Status", "2", "BranchId", "SoldById")),

	/** Sapo: webhook đơn hàng (orders/paid). Ánh xạ gợi ý, chỉnh được trên giao diện. */
	SAPO("Sapo", false, mapping("", "name", "id", "processed_at", "total_price", "", "customer.phone",
			"customer.first_name", "cancelled_at", "*", "location_id", "user_id")),

	/** CukCuk (MISA): webhook hoá đơn bán hàng. Ánh xạ gợi ý, chỉnh được trên giao diện. */
	CUKCUK("CukCuk", false, mapping("Data[*]", "RefNo", "RefId", "RefDate", "TotalAmount", "TableName",
			"CustomerTel", "CustomerName", "PaymentStatus", "", "BranchId", "EmployeeCode")),

	/** iPOS: webhook hoá đơn. Ánh xạ gợi ý, chỉnh được trên giao diện. */
	IPOS("iPOS", false, mapping("data[*]", "bill_code", "bill_id", "payment_time", "total_amount", "table_name",
			"customer_phone", "customer_name", "status", "", "store_id", "cashier_code")),

	/** POS khác hoặc phần mềm trung gian: gửi theo định dạng chuẩn của CX-SHIELD. */
	OTHER("Khác (định dạng chuẩn)", false, mapping("", "invoice_code", "id", "paid_at", "amount", "table_code",
			"customer_phone", "customer_name", "status", "", "branch_id", "cashier_code"));

	/** Các khoá hợp lệ của bảng ánh xạ trường. */
	public static final String[] MAPPING_KEYS = { "items", "invoiceCode", "externalId", "paidAt", "amount", "tableCode",
			"customerPhone", "customerName", "status", "cancelledValues", "branchId", "cashierCode" };

	private final String label;
	private final boolean supportsApi;
	private final Map<String, String> defaultMapping;

	PosProvider(String label, boolean supportsApi, Map<String, String> defaultMapping) {
		this.label = label;
		this.supportsApi = supportsApi;
		this.defaultMapping = defaultMapping;
	}

	public String label() {
		return label;
	}

	public boolean supportsApi() {
		return supportsApi;
	}

	public Map<String, String> defaultMapping() {
		return new LinkedHashMap<>(defaultMapping);
	}

	public static PosProvider parse(String value) {
		if (value == null || value.isBlank()) {
			throw ApiException.badRequest("POS_PROVIDER_REQUIRED", "Vui lòng chọn phần mềm POS.");
		}
		try {
			return PosProvider.valueOf(value.trim().toUpperCase(Locale.ROOT));
		}
		catch (IllegalArgumentException ex) {
			throw ApiException.badRequest("POS_PROVIDER_INVALID", "Phần mềm POS không được hỗ trợ: " + value);
		}
	}

	private static Map<String, String> mapping(String items, String invoiceCode, String externalId, String paidAt,
			String amount, String tableCode, String customerPhone, String customerName, String status,
			String cancelledValues, String branchId, String cashierCode) {
		Map<String, String> map = new LinkedHashMap<>();
		map.put("items", items);
		map.put("invoiceCode", invoiceCode);
		map.put("externalId", externalId);
		map.put("paidAt", paidAt);
		map.put("amount", amount);
		map.put("tableCode", tableCode);
		map.put("customerPhone", customerPhone);
		map.put("customerName", customerName);
		map.put("status", status);
		map.put("cancelledValues", cancelledValues);
		map.put("branchId", branchId);
		map.put("cashierCode", cashierCode);
		return map;
	}

}
