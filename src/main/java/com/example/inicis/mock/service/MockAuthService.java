package com.example.inicis.mock.service;

import java.security.MessageDigest;
import java.util.Base64;
import java.util.Random;

import org.springframework.stereotype.Service;

/**
 * Mock 인증 데이터 생성 서비스
 */
@Service
public class MockAuthService {

    /**
     * 이름과 생년월일로 만든 CI. 같은 사람은 항상 같은 값이다.
     */
    public String generateCi(String name, String birthDate) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest((name + "|" + birthDate).getBytes(java.nio.charset.StandardCharsets.UTF_8));
            return "MOCKCI-" + Base64.getUrlEncoder().withoutPadding().encodeToString(hash);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    /**
     * 미리 정의된 테스트 사용자 목록
     */
    public static class TestUsers {
        public static final String[][] USERS = {
            {"홍길동", "19900101", "01012345678"},
            {"김철수", "19850515", "01087654321"},
            {"이영희", "19950303", "01055556666"},
            {"박민수", "19881212", "01099998888"},
            {"정수진", "19920707", "01011112222"}
        };

        public static String[] getRandomUser() {
            return USERS[new Random().nextInt(USERS.length)];
        }
    }
}
