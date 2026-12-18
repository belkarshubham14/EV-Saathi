package com.evsaathi.backend.evagent;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "refunds")
public class WalletRefund {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "source_transaction_id", nullable = false, unique = true)
    private WalletTransaction sourceTransaction;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "refund_transaction_id", nullable = false, unique = true)
    private WalletTransaction refundTransaction;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal actualAmount;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal refundAmount;

    @Column(nullable = false, length = 16)
    private String status;

    @Column(nullable = false)
    private Instant createdAt;

    protected WalletRefund() {
    }

    public WalletRefund(
            WalletTransaction sourceTransaction,
            WalletTransaction refundTransaction,
            BigDecimal actualAmount,
            BigDecimal refundAmount) {
        this.sourceTransaction = sourceTransaction;
        this.refundTransaction = refundTransaction;
        this.actualAmount = actualAmount;
        this.refundAmount = refundAmount;
        this.status = "COMPLETED";
        this.createdAt = Instant.now();
    }

    public Long getId() { return id; }
    public WalletTransaction getSourceTransaction() { return sourceTransaction; }
    public WalletTransaction getRefundTransaction() { return refundTransaction; }
    public BigDecimal getActualAmount() { return actualAmount; }
    public BigDecimal getRefundAmount() { return refundAmount; }
    public String getStatus() { return status; }
    public Instant getCreatedAt() { return createdAt; }
}
