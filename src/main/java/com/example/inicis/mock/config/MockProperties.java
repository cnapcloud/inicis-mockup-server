package com.example.inicis.mock.config;

import java.util.ArrayList;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import lombok.Data;

/**
 * Mock Server 설정
 */
@Data
@Component
@ConfigurationProperties(prefix = "inicis.mock")
public class MockProperties {

    /**
     * 가맹점 목록. 요청의 authHash 검증에 apiKey 를 쓴다.
     */
    private List<Merchant> merchants = new ArrayList<>();

    /**
     * 등록된 이용 도메인. successUrl/failUrl 의 호스트가 여기에 있어야 한다.
     */
    private List<String> registeredDomains = new ArrayList<>(List.of("localhost"));

    /**
     * 결과 필드 암호화용 SEED 키/IV (각 16바이트)
     */
    private String seedKey;
    private String seedIv;

    /**
     * 인증 완료 후 결과를 조회할 수 있는 시간(초)
     */
    private long resultTtlSeconds = 300;

    /**
     * 결과 조회 URL(authReqUrl)의 기준 주소. Keycloak 서버가 접근할 수 있는 주소여야 한다.
     */
    private String lookupBaseUrl = "http://localhost:9091";

    /**
     * 자동 성공 모드. true 면 인증 화면 없이 임의 테스트 사용자로 성공 처리한다.
     */
    private boolean autoSuccess = false;

    /**
     * 인증 지연 시간 (밀리초)
     */
    private long authDelayMs = 2000;

    @Data
    public static class Merchant {
        private String mid;
        private String apiKey;
    }

    public Merchant findMerchant(String mid) {
        return merchants.stream().filter(m -> m.getMid() != null && m.getMid().equals(mid)).findFirst().orElse(null);
    }
}
