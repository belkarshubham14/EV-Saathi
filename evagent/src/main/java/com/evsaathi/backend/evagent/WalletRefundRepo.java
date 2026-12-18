package com.evsaathi.backend.evagent;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface WalletRefundRepo extends JpaRepository<WalletRefund, Long> {
    Optional<WalletRefund> findBySourceTransactionId(Long sourceTransactionId);
}
