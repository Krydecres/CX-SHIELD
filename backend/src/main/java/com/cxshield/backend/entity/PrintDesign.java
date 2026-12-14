package com.cxshield.backend.entity;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.Instant;
import java.util.UUID;

@JsonIgnoreProperties(ignoreUnknown = true)
@JsonInclude(JsonInclude.Include.NON_NULL)
public class PrintDesign {
    @JsonProperty("id")
    private UUID id;

    @JsonProperty("business_id")
    private UUID businessId;

    @JsonProperty("qr_code_id")
    private UUID qrCodeId;

    @JsonProperty("template")
    private String template;

    @JsonProperty("brand_name")
    private String brandName;

    @JsonProperty("cta_text")
    private String ctaText;

    @JsonProperty("color")
    private String color;

    @JsonProperty("logo_url")
    private String logoUrl;

    @JsonProperty("export_format")
    private String exportFormat;

    @JsonProperty("size")
    private String size;

    @JsonProperty("file_url")
    private String fileUrl;

    @JsonProperty("created_at")
    private Instant createdAt;

    @JsonProperty("updated_at")
    private Instant updatedAt;

    public PrintDesign() {
        this.id = UUID.randomUUID();
        this.template = "TABLE_TENT_A6";
        this.ctaText = "Quét mã để đánh giá & nhận ưu đãi";
        this.color = "#1E3A8A";
        this.exportFormat = "PDF";
        this.size = "A6";
        this.createdAt = Instant.now();
        this.updatedAt = Instant.now();
    }

    public PrintDesign(UUID id, UUID businessId, UUID qrCodeId, String template,
                       String brandName, String ctaText, String color, String logoUrl,
                       String exportFormat, String size, String fileUrl) {
        this.id = id != null ? id : UUID.randomUUID();
        this.businessId = businessId;
        this.qrCodeId = qrCodeId;
        this.template = template != null ? template : "TABLE_TENT_A6";
        this.brandName = brandName;
        this.ctaText = ctaText != null ? ctaText : "Quét mã để đánh giá & nhận ưu đãi";
        this.color = color != null ? color : "#1E3A8A";
        this.logoUrl = logoUrl;
        this.exportFormat = exportFormat != null ? exportFormat : "PDF";
        this.size = size != null ? size : "A6";
        this.fileUrl = fileUrl;
        this.createdAt = Instant.now();
        this.updatedAt = Instant.now();
    }

    public UUID getId() { return id; }
    public void setId(UUID id) { this.id = id; }

    public UUID getBusinessId() { return businessId; }
    public void setBusinessId(UUID businessId) { this.businessId = businessId; }

    public UUID getQrCodeId() { return qrCodeId; }
    public void setQrCodeId(UUID qrCodeId) { this.qrCodeId = qrCodeId; }

    public String getTemplate() { return template; }
    public void setTemplate(String template) { this.template = template; }

    public String getBrandName() { return brandName; }
    public void setBrandName(String brandName) { this.brandName = brandName; }

    public String getCtaText() { return ctaText; }
    public void setCtaText(String ctaText) { this.ctaText = ctaText; }

    public String getColor() { return color; }
    public void setColor(String color) { this.color = color; }

    public String getLogoUrl() { return logoUrl; }
    public void setLogoUrl(String logoUrl) { this.logoUrl = logoUrl; }

    public String getExportFormat() { return exportFormat; }
    public void setExportFormat(String exportFormat) { this.exportFormat = exportFormat; }

    public String getSize() { return size; }
    public void setSize(String size) { this.size = size; }

    public String getFileUrl() { return fileUrl; }
    public void setFileUrl(String fileUrl) { this.fileUrl = fileUrl; }

    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }

    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}