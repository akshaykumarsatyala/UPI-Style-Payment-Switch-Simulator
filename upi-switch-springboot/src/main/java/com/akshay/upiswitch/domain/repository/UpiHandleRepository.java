package com.akshay.upiswitch.domain.repository;

import com.akshay.upiswitch.domain.entity.UpiHandle;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface UpiHandleRepository extends JpaRepository<UpiHandle, Long> {
    Optional<UpiHandle> findByVpa(String vpa);
    List<UpiHandle> findAllByOrderByVpaAsc();
}
