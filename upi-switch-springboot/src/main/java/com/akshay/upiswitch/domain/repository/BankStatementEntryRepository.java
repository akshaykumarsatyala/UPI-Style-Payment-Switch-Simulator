package com.akshay.upiswitch.domain.repository;

import com.akshay.upiswitch.domain.entity.BankStatementEntry;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface BankStatementEntryRepository extends JpaRepository<BankStatementEntry, Long> {
    List<BankStatementEntry> findByDirection(String direction);
}
