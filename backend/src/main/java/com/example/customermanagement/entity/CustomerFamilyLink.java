package com.example.customermanagement.entity;

import javax.persistence.*;

@Entity
@Table(name = "customer_family_links",
        uniqueConstraints = @UniqueConstraint(columnNames = {"owner_customer_id", "family_customer_id"}))
public class CustomerFamilyLink {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "owner_customer_id", nullable = false)
    private Customer ownerCustomer;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "family_customer_id", nullable = false)
    private Customer familyCustomer;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Customer getOwnerCustomer() {
        return ownerCustomer;
    }

    public void setOwnerCustomer(Customer ownerCustomer) {
        this.ownerCustomer = ownerCustomer;
    }

    public Customer getFamilyCustomer() {
        return familyCustomer;
    }

    public void setFamilyCustomer(Customer familyCustomer) {
        this.familyCustomer = familyCustomer;
    }
}