package com.example.customermanagement.repository;

import com.example.customermanagement.entity.Customer;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface CustomerRepository extends JpaRepository<Customer, Long> {

    Optional<Customer> findByNicNumber(String nicNumber);

    List<Customer> findByNicNumberIn(List<String> nicNumbers);

    @EntityGraph(attributePaths = {"mobileNumbers", "addresses", "addresses.city", "addresses.country", "familyLinks", "familyLinks.familyCustomer"})
    Optional<Customer> findWithDetailsById(Long id);

    @Query("select c from Customer c order by c.name asc")
    Page<Customer> findTableView(Pageable pageable);

    @Query("select c from Customer c where lower(c.name) like lower(concat('%', :search, '%')) or lower(c.nicNumber) like lower(concat('%', :search, '%')) order by c.name asc")
    Page<Customer> searchCustomers(@Param("search") String search, Pageable pageable);

    @Query("select c.id from Customer c where c.nicNumber in :nicNumbers")
    List<Long> findIdsByNicNumbers(@Param("nicNumbers") List<String> nicNumbers);
}