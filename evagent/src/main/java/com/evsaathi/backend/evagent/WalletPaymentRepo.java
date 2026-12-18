package com.evsaathi.backend.evagent;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface WalletPaymentRepo extends JpaRepository<WalletPayment, Long> {
    Optional<WalletPayment> findByWalletIdAndIdempotencyKey(Long walletId, String idempotencyKey);
}
