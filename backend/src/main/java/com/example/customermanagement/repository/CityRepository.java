package com.example.customermanagement.repository;

import com.example.customermanagement.entity.City;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CityRepository extends JpaRepository<City, Long> {
    List<City> findByCountryIdOrderByNameAsc(Long countryId);
}