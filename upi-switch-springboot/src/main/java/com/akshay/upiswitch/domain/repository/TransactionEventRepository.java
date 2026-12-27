package com.akshay.upiswitch.domain.repository;

import com.akshay.upiswitch.domain.entity.TransactionEvent;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface TransactionEventRepository extends JpaRepository<TransactionEvent, Long> {
    List<TransactionEvent> findAllByOrderByCreatedAtDesc(Pageable pageable);
    List<TransactionEvent> findByUtrOrderByCreatedAtAsc(String utr);
}
