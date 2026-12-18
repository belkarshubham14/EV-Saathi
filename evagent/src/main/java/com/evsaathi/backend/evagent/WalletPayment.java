package com.evsaathi.backend.evagent;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "payments", uniqueConstraints =
        @UniqueConstraint(columnNames = {"wallet_id", "idempotency_key"}))
public class WalletPayment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "wallet_id", nullable = false)
    private Wallet wallet;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "wallet_transaction_id", nullable = false, unique = true)
    private WalletTransaction transaction;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal amount;

    @Column(nullable = false, length = 32)
    private String paymentMethod;

    @Column(nullable = false, length = 16)
    private String status;

    @Column(nullable = false)
    private boolean demo;

    @Column(name = "idempotency_key", nullable = false, length = 80)
    private String idempotencyKey;

    @Column(nullable = false)
    private Instant createdAt;

    protected WalletPayment() {
    }

    public WalletPayment(
            Wallet wallet, WalletTransaction transaction, BigDecimal amount, String paymentMethod, String status,
            boolean demo, String idempotencyKey) {
        this.wallet = wallet;
        this.transaction = transaction;
        this.amount = amount;
        this.paymentMethod = paymentMethod;
        this.status = status;
        this.demo = demo;
        this.idempotencyKey = idempotencyKey;
        this.createdAt = Instant.now();
    }

    public Long getId() { return id; }
    public Wallet getWallet() { return wallet; }
    public WalletTransaction getTransaction() { return transaction; }
    public BigDecimal getAmount() { return amount; }
    public String getPaymentMethod() { return paymentMethod; }
    public String getStatus() { return status; }
    public boolean isDemo() { return demo; }
    public String getIdempotencyKey() { return idempotencyKey; }
    public Instant getCreatedAt() { return createdAt; }
}
