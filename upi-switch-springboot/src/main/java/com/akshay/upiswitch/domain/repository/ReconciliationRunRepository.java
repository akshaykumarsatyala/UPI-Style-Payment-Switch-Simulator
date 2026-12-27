package com.akshay.upiswitch.domain.repository;

import com.akshay.upiswitch.domain.entity.ReconciliationRun;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface ReconciliationRunRepository extends JpaRepository<ReconciliationRun, Long> {
    List<ReconciliationRun> findAllByOrderByRunAtDesc();
}
