package com.example.customermanagement.repository;

import com.example.customermanagement.entity.CustomerFamilyLink;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CustomerFamilyLinkRepository extends JpaRepository<CustomerFamilyLink, Long> {
    void deleteByOwnerCustomerId(Long ownerCustomerId);
    void deleteByFamilyCustomerId(Long familyCustomerId);
}