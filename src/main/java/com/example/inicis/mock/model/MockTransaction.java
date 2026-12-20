package com.example.inicis.mock.model;

import java.time.Instant;

import lombok.Getter;
import lombok.Setter;

/**
 * 인증 거래 한 건의 상태.
 */
@Getter
@Setter
public class MockTransaction {

    private final String tradeId;
    private final String mid;
    private final String successUrl;
    private final String failUrl;
    private final Instant createdAt;

    private String txid;
    private Instant completedAt;
    private boolean completed;
    private boolean lookedUp;
    private LookupScenario scenario = LookupScenario.NORMAL;

    private String name;
    private String birthDate;
    private String phoneNumber;

    public MockTransaction(String tradeId, String mid, String successUrl, String failUrl, Instant createdAt) {
        this.tradeId = tradeId;
        this.mid = mid;
        this.successUrl = successUrl;
        this.failUrl = failUrl;
        this.createdAt = createdAt;
    }
}
