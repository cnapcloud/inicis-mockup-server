package com.example.inicis.mock.model;

/**
 * 결과 조회 시 재현할 시나리오.
 */
public enum LookupScenario {
    /** 정상 응답 */
    NORMAL,
    /** 조회 시점에 이미 만료된 것으로 응답 (9300) */
    EXPIRED,
    /** 무결성 값(mac)이 맞지 않는 응답 */
    MAC_MISMATCH;

    public static LookupScenario from(String value) {
        if (value == null || value.isBlank()) {
            return NORMAL;
        }
        try {
            return valueOf(value.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            return NORMAL;
        }
    }
}
