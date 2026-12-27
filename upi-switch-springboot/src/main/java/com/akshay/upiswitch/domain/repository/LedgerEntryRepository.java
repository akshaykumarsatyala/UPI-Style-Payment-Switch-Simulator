package com.akshay.upiswitch.domain.repository;

import com.akshay.upiswitch.domain.entity.LedgerEntry;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface LedgerEntryRepository extends JpaRepository<LedgerEntry, Long> {
    List<LedgerEntry> findAllByOrderByCreatedAtDesc(Pageable pageable);
    List<LedgerEntry> findByUtrOrderByCreatedAtAsc(String utr);
    List<LedgerEntry> findByEntryTypeAndDirection(String entryType, String direction);
    List<LedgerEntry> findByEntryTypeAndDirectionAndSettlementBatchIdIsNull(String entryType, String direction);
    long countByEntryTypeAndDirection(String entryType, String direction);
}
