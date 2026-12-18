package com.evsaathi.backend.evagent;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

public interface WalletTransactionRepo extends JpaRepository<WalletTransaction, Long> {

    List<WalletTransaction> findByWalletIdOrderByCreatedAtDesc(Long walletId);

    Optional<WalletTransaction> findByWalletIdAndIdempotencyKey(Long walletId, String idempotencyKey);

    Optional<WalletTransaction> findByIdAndWalletId(Long id, Long walletId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select transaction from WalletTransaction transaction where transaction.id = :id")
    Optional<WalletTransaction> findByIdForUpdate(@Param("id") Long id);

    @Query("select coalesce(sum(transaction.amount), 0) from WalletTransaction transaction "
            + "where transaction.wallet.id = :walletId and transaction.type = :type")
    BigDecimal sumAmountByWalletIdAndType(
            @Param("walletId") Long walletId, @Param("type") String type);
}
