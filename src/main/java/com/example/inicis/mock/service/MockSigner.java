package com.example.inicis.mock.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * 요청 해시(authHash)와 응답 무결성 값(mac) 계산. 이어 붙이는 순서는 Keycloak 쪽 InicisSaProtocol 과 같다.
 */
public final class MockSigner {

    private MockSigner() {
    }

    public static String sha256Hex(String... parts) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            for (String part : parts) {
                digest.update((part == null ? "" : part).getBytes(StandardCharsets.UTF_8));
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** authHash = SHA-256(MID + mTxid + timestamp + apiKey) */
    public static String authHash(String mid, String tradeId, String timestamp, String apiKey) {
        return sha256Hex(mid, tradeId, timestamp, apiKey);
    }

    /** mac = SHA-256(MID + signdate + userCi(암호문) + mTxid + txid) */
    public static String mac(String mid, String signDate, String encryptedCi, String tradeId, String txid) {
        return sha256Hex(mid, signDate, encryptedCi, tradeId, txid);
    }

    public static boolean matches(String expected, String actual) {
        return expected != null && actual != null && MessageDigest.isEqual(
                expected.toLowerCase().getBytes(StandardCharsets.UTF_8),
                actual.toLowerCase().getBytes(StandardCharsets.UTF_8));
    }
}
