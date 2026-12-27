package com.akshay.upiswitch.domain.repository;

import com.akshay.upiswitch.domain.entity.Bank;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BankRepository extends JpaRepository<Bank, String> {
}
