package com.example.inicis.mock.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/**
 * Keycloak 쪽 InicisTestFixtures 와 같은 벡터. 한쪽만 바뀌면 이 테스트가 깨진다.
 */
class MockSignerAndCipherTest {

    private static final String KEY = "0123456789abcdef";
    private static final String IV = "fedcba9876543210";

    @Test
    void authHash_matchesSharedVector() {
        assertEquals("3afb9d872114ff02f889d1544a63e04d7b7223798940a39752860cdad5fb6db0",
                MockSigner.authHash("CIC12345678", "TRADE00000000000001", "20261220120000", "mock-api-key"));
    }

    @Test
    void encrypt_matchesSharedVectors() {
        MockSeedCipher cipher = new MockSeedCipher(KEY, IV);

        assertEquals("A57oCGteIIIsd0HN3o9pAw==", cipher.encrypt("홍길동"));
        assertEquals("W9NLaqY81ZrWH1lO81oqGQ==", cipher.encrypt("19900101"));
        assertEquals("vOEcbqEeAJHIzyV8WU1y6w==", cipher.encrypt("01012345678"));
        assertEquals("bziaZxJnB9RATmWThsCpEg==", cipher.encrypt("CI-VALUE-0001"));
    }

    @Test
    void decrypt_roundTrips() {
        MockSeedCipher cipher = new MockSeedCipher(KEY, IV);

        assertEquals("홍길동", cipher.decrypt(cipher.encrypt("홍길동")));
    }

    @Test
    void cipher_rejectsWrongKeyLength() {
        assertThrows(IllegalArgumentException.class, () -> new MockSeedCipher("short", IV));
    }

    @Test
    void matches_ignoresCase() {
        assertTrue(MockSigner.matches("ABC", "abc"));
        assertFalse(MockSigner.matches("abc", null));
    }

    @Test
    void generateCi_isStablePerPerson() {
        MockAuthService service = new MockAuthService();

        assertEquals(service.generateCi("홍길동", "19900101"), service.generateCi("홍길동", "19900101"));
        assertFalse(service.generateCi("홍길동", "19900101").equals(service.generateCi("김철수", "19850515")));
    }
}
