package com.cxshield.backend.entity;

public enum PrintTemplate {
    TABLE_TENT_A6("TABLE_TENT_A6", "Biển để bàn tam giác (A6)"),
    COUNTER_STAND_A5("COUNTER_STAND_A5", "Đế mica quầy thu ngân (A5)"),
    WINDOW_STICKER("WINDOW_STICKER", "Decal dán cửa kính / quầy"),
    CARD_NFC("CARD_NFC", "Thẻ chạm NFC để bàn");

    private final String dbValue;
    private final String displayName;

    PrintTemplate(String dbValue, String displayName) {
        this.dbValue = dbValue;
        this.displayName = displayName;
    }

    public String getDbValue() {
        return dbValue;
    }

    public String getDisplayName() {
        return displayName;
    }

    public static PrintTemplate fromDbValue(String dbValue) {
        for (PrintTemplate template : values()) {
            if (template.dbValue.equals(dbValue)) {
                return template;
            }
        }
        return TABLE_TENT_A6;
    }
}