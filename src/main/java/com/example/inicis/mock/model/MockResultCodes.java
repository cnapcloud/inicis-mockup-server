package com.example.inicis.mock.model;

/**
 * Mock 결과 코드. 가이드에 있는 코드(0000, 9002, 9005, 9011, 9300, 9301, 9302)는 같은 값을 쓰고,
 * 9001 과 9100 은 Mock 에서 임의로 정한 값이다.
 */
public final class MockResultCodes {

    public static final String OK = "0000";
    public static final String INVALID_MERCHANT = "9001";
    public static final String MISSING_PARAMETER = "9002";
    public static final String INVALID_DOMAIN = "9005";
    public static final String ALREADY_PROCESSED = "9011";
    public static final String USER_CANCEL = "9100";
    public static final String NOT_FOUND = "9300";
    public static final String LOOKUP_ONCE = "9301";
    public static final String SIGNATURE_FAILED = "9302";

    private MockResultCodes() {
    }
}
