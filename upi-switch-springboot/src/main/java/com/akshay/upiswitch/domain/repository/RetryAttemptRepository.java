package com.akshay.upiswitch.domain.repository;

import com.akshay.upiswitch.domain.entity.RetryAttempt;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface RetryAttemptRepository extends JpaRepository<RetryAttempt, Long> {
    List<RetryAttempt> findByUtrOrderByAttemptNoAsc(String utr);
}
