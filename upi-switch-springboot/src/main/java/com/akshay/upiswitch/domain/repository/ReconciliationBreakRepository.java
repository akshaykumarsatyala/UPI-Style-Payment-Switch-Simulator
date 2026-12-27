package com.akshay.upiswitch.domain.repository;

import com.akshay.upiswitch.domain.entity.ReconciliationBreak;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface ReconciliationBreakRepository extends JpaRepository<ReconciliationBreak, Long> {
    List<ReconciliationBreak> findAllByOrderByCreatedAtDesc();
    List<ReconciliationBreak> findByResolvedFalseOrderByCreatedAtDesc();
    long countByResolvedFalse();
}
