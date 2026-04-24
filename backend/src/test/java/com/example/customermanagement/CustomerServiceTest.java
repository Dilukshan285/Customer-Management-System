package com.example.customermanagement;

import com.example.customermanagement.dto.CustomerRequest;
import com.example.customermanagement.dto.CustomerResponse;
import com.example.customermanagement.entity.Customer;
import com.example.customermanagement.repository.AddressRepository;
import com.example.customermanagement.repository.CityRepository;
import com.example.customermanagement.repository.CountryRepository;
import com.example.customermanagement.repository.CustomerFamilyLinkRepository;
import com.example.customermanagement.repository.CustomerPhoneRepository;
import com.example.customermanagement.repository.CustomerRepository;
import com.example.customermanagement.service.CustomerService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CustomerServiceTest {

    @Mock
    private CustomerRepository customerRepository;

    @Mock
    private CustomerPhoneRepository customerPhoneRepository;

    @Mock
    private AddressRepository addressRepository;

    @Mock
    private CustomerFamilyLinkRepository customerFamilyLinkRepository;

    @Mock
    private CityRepository cityRepository;

    @Mock
    private CountryRepository countryRepository;

    @InjectMocks
    private CustomerService customerService;

    @Test
    void createCustomer_mapsCoreFields() {
        CustomerRequest request = new CustomerRequest();
        request.setName("Nimal");
        request.setDateOfBirth(LocalDate.of(1990, 1, 1));
        request.setNicNumber("900011111V");

        when(customerRepository.findByNicNumber("900011111V")).thenReturn(Optional.empty());
        when(customerRepository.save(any(Customer.class))).thenAnswer(invocation -> {
            Customer customer = invocation.getArgument(0);
            customer.setId(10L);
            return customer;
        });
        Customer persisted = new Customer();
        persisted.setId(10L);
        persisted.setName("Nimal");
        persisted.setDateOfBirth(LocalDate.of(1990, 1, 1));
        persisted.setNicNumber("900011111V");
        when(customerRepository.findWithDetailsById(10L)).thenReturn(Optional.of(persisted));

        CustomerResponse response = customerService.createCustomer(request);

        assertThat(response.getNicNumber()).isEqualTo("900011111V");
        verify(customerRepository).save(any(Customer.class));
    }
}