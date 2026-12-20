package com.example.inicis.mock;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * KG 이니시스 통합인증 Mock Server.
 * 요청 form POST, 브라우저 리다이렉트로 결과 코드 전달, 서버 간 결과 조회 API 3단계를 흉내 낸다.
 */
@SpringBootApplication
public class InicisMockServerApplication {

    public static void main(String[] args) {
        SpringApplication.run(InicisMockServerApplication.class, args);
    }
}
