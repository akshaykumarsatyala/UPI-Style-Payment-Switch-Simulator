package com.akshay.upiswitch.service;

import com.akshay.upiswitch.domain.entity.UpiAccount;
import com.akshay.upiswitch.domain.entity.UpiHandle;
import com.akshay.upiswitch.domain.repository.UpiAccountRepository;
import com.akshay.upiswitch.domain.repository.UpiHandleRepository;
import org.springframework.stereotype.Component;

import java.util.NoSuchElementException;

@Component
public class VpaResolver {
    private final UpiHandleRepository handles;
    private final UpiAccountRepository accounts;

    public VpaResolver(UpiHandleRepository handles, UpiAccountRepository accounts) {
        this.handles = handles;
        this.accounts = accounts;
    }

    public UpiHandle handle(String vpa) {
        return handles.findByVpa(vpa.trim().toLowerCase())
                .orElseThrow(() -> new IllegalArgumentException("Unknown UPI handle (VPA): " + vpa));
    }

    public UpiAccount account(String vpa) {
        UpiHandle h = handle(vpa);
        return accounts.findById(h.getAccountId())
                .orElseThrow(() -> new NoSuchElementException("Account not found for VPA: " + vpa));
    }
}
