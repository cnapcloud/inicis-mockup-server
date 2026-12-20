package com.example.inicis.mock.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import com.example.inicis.mock.config.MockProperties;
import com.example.inicis.mock.model.MockTransaction;

/**
 * 인증 거래 저장소 (메모리). 가맹점 거래번호(mTxid) 중복을 막고, 결과 조회를 1회로 제한한다.
 */
@Component
public class MockTransactionStore {

    private static final Duration PENDING_RETENTION = Duration.ofMinutes(30);

    private final MockProperties properties;
    private final Clock clock;
    private final Map<String, MockTransaction> byTradeId = new ConcurrentHashMap<>();
    private final Map<String, MockTransaction> byTxid = new ConcurrentHashMap<>();

    @Autowired
    public MockTransactionStore(MockProperties properties) {
        this(properties, Clock.systemUTC());
    }

    MockTransactionStore(MockProperties properties, Clock clock) {
        this.properties = properties;
        this.clock = clock;
    }

    /**
     * 새 거래를 등록한다. 같은 거래번호가 이미 있으면 null.
     */
    public MockTransaction register(String tradeId, String mid, String successUrl, String failUrl) {
        purgeExpired();
        MockTransaction transaction = new MockTransaction(tradeId, mid, successUrl, failUrl, clock.instant());
        return byTradeId.putIfAbsent(tradeId, transaction) == null ? transaction : null;
    }

    public MockTransaction findPending(String tradeId) {
        MockTransaction transaction = tradeId == null ? null : byTradeId.get(tradeId);
        return transaction == null || transaction.isCompleted() ? null : transaction;
    }

    /**
     * 거래를 완료로 표시하고 이니시스 거래 ID(txid)를 발급한다.
     */
    public synchronized String complete(MockTransaction transaction, String name, String birthDate, String phoneNumber) {
        String txid = "TX" + UUID.randomUUID().toString().replace("-", "").substring(0, 24);
        transaction.setTxid(txid);
        transaction.setName(name);
        transaction.setBirthDate(birthDate);
        transaction.setPhoneNumber(phoneNumber);
        transaction.setCompleted(true);
        transaction.setCompletedAt(clock.instant());
        byTxid.put(txid, transaction);
        return txid;
    }

    /**
     * 실패(취소 등)로 끝난 거래. 같은 거래번호로 다시 요청할 수 없고 조회할 결과도 없다.
     */
    public synchronized void fail(MockTransaction transaction) {
        transaction.setCompleted(true);
        transaction.setCompletedAt(clock.instant());
    }

    public MockTransaction findByTxid(String txid) {
        return txid == null ? null : byTxid.get(txid);
    }

    public boolean isExpired(MockTransaction transaction) {
        Instant completedAt = transaction.getCompletedAt();
        return completedAt == null
                || completedAt.plusSeconds(properties.getResultTtlSeconds()).isBefore(clock.instant());
    }

    /**
     * 조회 처리 표시. 이미 조회했으면 false.
     */
    public synchronized boolean markLookedUp(MockTransaction transaction) {
        if (transaction.isLookedUp()) {
            return false;
        }
        transaction.setLookedUp(true);
        return true;
    }

    public Instant now() {
        return clock.instant();
    }

    private void purgeExpired() {
        Instant now = clock.instant();
        byTradeId.values().removeIf(t -> {
            boolean stale = t.isCompleted()
                    ? isExpired(t)
                    : t.getCreatedAt().plus(PENDING_RETENTION).isBefore(now);
            if (stale && t.getTxid() != null) {
                byTxid.remove(t.getTxid());
            }
            return stale;
        });
    }
}
