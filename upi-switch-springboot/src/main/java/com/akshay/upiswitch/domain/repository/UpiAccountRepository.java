package com.akshay.upiswitch.domain.repository;

import com.akshay.upiswitch.domain.entity.UpiAccount;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.Optional;

public interface UpiAccountRepository extends JpaRepository<UpiAccount, Long> {
    Optional<UpiAccount> findByAccountNo(String accountNo);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT a FROM UpiAccount a WHERE a.id = :id")
    Optional<UpiAccount> findByIdForUpdate(@Param("id") Long id);
}
