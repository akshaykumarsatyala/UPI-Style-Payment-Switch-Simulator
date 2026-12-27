package com.akshay.upiswitch.domain.repository;

import com.akshay.upiswitch.domain.entity.SettlementBatch;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface SettlementBatchRepository extends JpaRepository<SettlementBatch, Long> {
    List<SettlementBatch> findAllByOrderByCreatedAtDesc();
}
