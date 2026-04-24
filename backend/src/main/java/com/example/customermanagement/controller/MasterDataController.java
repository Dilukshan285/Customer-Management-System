package com.example.customermanagement.controller;

import com.example.customermanagement.dto.MasterDataResponse;
import com.example.customermanagement.service.CustomerService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/master-data")
public class MasterDataController {

    private final CustomerService customerService;

    public MasterDataController(CustomerService customerService) {
        this.customerService = customerService;
    }

    @GetMapping("/countries")
    public List<MasterDataResponse> listCountries() {
        return customerService.listCountries();
    }

    @GetMapping("/cities")
    public List<MasterDataResponse> listCities(@RequestParam Long countryId) {
        return customerService.listCities(countryId);
    }
}