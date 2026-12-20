package com.example.inicis.mock.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.example.inicis.mock.service.MockSeedCipher;

@Configuration
public class MockConfig {

    @Bean
    public MockSeedCipher mockSeedCipher(MockProperties properties) {
        return new MockSeedCipher(properties.getSeedKey(), properties.getSeedIv());
    }
}
