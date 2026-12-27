package com.akshay.upiswitch.domain.repository;

import com.akshay.upiswitch.domain.entity.Reversal;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface ReversalRepository extends JpaRepository<Reversal, Long> {
    Optional<Reversal> findByUtr(String utr);
    List<Reversal> findAllByOrderByCreatedAtDesc();
}
