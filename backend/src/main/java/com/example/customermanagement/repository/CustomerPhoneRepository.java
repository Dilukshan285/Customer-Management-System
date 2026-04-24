package com.example.customermanagement.repository;

import com.example.customermanagement.entity.CustomerPhone;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CustomerPhoneRepository extends JpaRepository<CustomerPhone, Long> {
    void deleteByCustomerId(Long customerId);
}