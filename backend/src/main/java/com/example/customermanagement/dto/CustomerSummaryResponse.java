package com.example.customermanagement.dto;

import java.time.LocalDate;

public class CustomerSummaryResponse {

    private Long id;
    private String name;
    private LocalDate dateOfBirth;
    private String nicNumber;

    public CustomerSummaryResponse() {
    }

    public CustomerSummaryResponse(Long id, String name, LocalDate dateOfBirth, String nicNumber) {
        this.id = id;
        this.name = name;
        this.dateOfBirth = dateOfBirth;
        this.nicNumber = nicNumber;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public LocalDate getDateOfBirth() {
        return dateOfBirth;
    }

    public void setDateOfBirth(LocalDate dateOfBirth) {
        this.dateOfBirth = dateOfBirth;
    }

    public String getNicNumber() {
        return nicNumber;
    }

    public void setNicNumber(String nicNumber) {
        this.nicNumber = nicNumber;
    }
}