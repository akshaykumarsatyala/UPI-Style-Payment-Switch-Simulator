package com.akshay.upiswitch.domain.repository;

import com.akshay.upiswitch.domain.PaymentStatus;
import com.akshay.upiswitch.domain.entity.PaymentTransaction;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface PaymentTransactionRepository extends JpaRepository<PaymentTransaction, Long> {
    Optional<PaymentTransaction> findByUtr(String utr);
    Optional<PaymentTransaction> findByClientTxnId(String clientTxnId);
    Optional<PaymentTransaction> findByIdempotencyKey(String idempotencyKey);
    Optional<PaymentTransaction> findFirstByRequestHashAndCreatedAtAfterOrderByCreatedAtDesc(String requestHash, LocalDateTime since);
    List<PaymentTransaction> findAllByOrderByCreatedAtDesc(Pageable pageable);
    List<PaymentTransaction> findByStatusOrderByCreatedAtDesc(PaymentStatus status, Pageable pageable);
    long countByStatus(PaymentStatus status);

    @Query("SELECT COALESCE(SUM(p.amount), 0) FROM PaymentTransaction p WHERE p.status = :status")
    BigDecimal sumAmountByStatus(@Param("status") PaymentStatus status);

    @Query("SELECT p.payerBankCode, COUNT(p), COALESCE(SUM(p.amount), 0) FROM PaymentTransaction p WHERE p.status = :status GROUP BY p.payerBankCode ORDER BY COALESCE(SUM(p.amount), 0) DESC")
    List<Object[]> summarizeByPayerBank(@Param("status") PaymentStatus status);

    @Query("SELECT p FROM PaymentTransaction p WHERE p.status = 'RETRY_PENDING' AND p.nextRetryAt <= :now ORDER BY p.nextRetryAt ASC")
    List<PaymentTransaction> findDueRetries(@Param("now") LocalDateTime now);
}
