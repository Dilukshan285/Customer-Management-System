package com.example.customermanagement.service;

import com.example.customermanagement.dto.AddressRequest;
import com.example.customermanagement.dto.CustomerRequest;
import com.example.customermanagement.dto.CustomerResponse;
import com.example.customermanagement.dto.CustomerSummaryResponse;
import com.example.customermanagement.entity.Address;
import com.example.customermanagement.entity.City;
import com.example.customermanagement.entity.Country;
import com.example.customermanagement.entity.Customer;
import com.example.customermanagement.entity.CustomerFamilyLink;
import com.example.customermanagement.entity.CustomerPhone;
import com.example.customermanagement.repository.AddressRepository;
import com.example.customermanagement.repository.CityRepository;
import com.example.customermanagement.repository.CountryRepository;
import com.example.customermanagement.repository.CustomerFamilyLinkRepository;
import com.example.customermanagement.repository.CustomerPhoneRepository;
import com.example.customermanagement.repository.CustomerRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class CustomerService {

    private final CustomerRepository customerRepository;
    private final CustomerPhoneRepository customerPhoneRepository;
    private final AddressRepository addressRepository;
    private final CustomerFamilyLinkRepository customerFamilyLinkRepository;
    private final CityRepository cityRepository;
    private final CountryRepository countryRepository;

    public CustomerService(CustomerRepository customerRepository,
                           CustomerPhoneRepository customerPhoneRepository,
                           AddressRepository addressRepository,
                           CustomerFamilyLinkRepository customerFamilyLinkRepository,
                           CityRepository cityRepository,
                           CountryRepository countryRepository) {
        this.customerRepository = customerRepository;
        this.customerPhoneRepository = customerPhoneRepository;
        this.addressRepository = addressRepository;
        this.customerFamilyLinkRepository = customerFamilyLinkRepository;
        this.cityRepository = cityRepository;
        this.countryRepository = countryRepository;
    }

    @Transactional(readOnly = true)
    public Page<CustomerSummaryResponse> listCustomers(int page, int size, String search) {
        Pageable pageable = PageRequest.of(page, size);
        Page<Customer> customers;
        if (search != null && !search.trim().isEmpty()) {
            customers = customerRepository.searchCustomers(search.trim(), pageable);
        } else {
            customers = customerRepository.findTableView(pageable);
        }
        return customers.map(c -> new CustomerSummaryResponse(c.getId(), c.getName(), c.getDateOfBirth(), c.getNicNumber()));
    }

    @Transactional(readOnly = true)
    public CustomerResponse getCustomer(Long id) {
        Customer customer = customerRepository.findWithDetailsById(id)
                .orElseThrow(() -> new NotFoundException("Customer not found: " + id));
        return mapToResponse(customer);
    }

    @Transactional
    public CustomerResponse createCustomer(CustomerRequest request) {
        if (customerRepository.findByNicNumber(request.getNicNumber()).isPresent()) {
            throw new DuplicateCustomerException("NIC number already exists");
        }
        Customer customer = new Customer();
        applyRequest(customer, request);
        Customer saved = customerRepository.save(customer);
        replaceRelations(saved, request);
        return getCustomer(saved.getId());
    }

    @Transactional
    public CustomerResponse updateCustomer(Long id, CustomerRequest request) {
        Customer customer = customerRepository.findWithDetailsById(id)
                .orElseThrow(() -> new NotFoundException("Customer not found: " + id));
        customerRepository.findByNicNumber(request.getNicNumber())
                .filter(existing -> !existing.getId().equals(id))
                .ifPresent(existing -> { throw new DuplicateCustomerException("NIC number already exists"); });
        applyRequest(customer, request);
        Customer saved = customerRepository.save(customer);
        replaceRelations(saved, request);
        return getCustomer(saved.getId());
    }

    @Transactional
    public void deleteCustomer(Long id) {
        Customer customer = customerRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Customer not found: " + id));

        customerFamilyLinkRepository.deleteByOwnerCustomerId(customer.getId());
        customerFamilyLinkRepository.deleteByFamilyCustomerId(customer.getId());
        addressRepository.deleteByCustomerId(customer.getId());
        customerPhoneRepository.deleteByCustomerId(customer.getId());
        customerRepository.delete(customer);
    }

    @Transactional
    public void deleteAllCustomers() {
        customerFamilyLinkRepository.deleteAllInBatch();
        addressRepository.deleteAllInBatch();
        customerPhoneRepository.deleteAllInBatch();
        customerRepository.deleteAllInBatch();
    }

    @Transactional(readOnly = true)
    public List<com.example.customermanagement.dto.MasterDataResponse> listCountries() {
        return countryRepository.findAll().stream()
                .map(country -> new com.example.customermanagement.dto.MasterDataResponse(country.getId(), country.getName()))
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<com.example.customermanagement.dto.MasterDataResponse> listCities(Long countryId) {
        return cityRepository.findByCountryIdOrderByNameAsc(countryId).stream()
                .map(city -> new com.example.customermanagement.dto.MasterDataResponse(city.getId(), city.getName()))
                .collect(Collectors.toList());
    }

    private void applyRequest(Customer customer, CustomerRequest request) {
        customer.setName(request.getName());
        customer.setDateOfBirth(request.getDateOfBirth());
        customer.setNicNumber(request.getNicNumber());
    }

    private void replaceRelations(Customer customer, CustomerRequest request) {
        customerPhoneRepository.deleteByCustomerId(customer.getId());
        addressRepository.deleteByCustomerId(customer.getId());
        customerFamilyLinkRepository.deleteByOwnerCustomerId(customer.getId());

        customer.getMobileNumbers().clear();
        customer.getAddresses().clear();
        customer.getFamilyLinks().clear();

        for (String mobileNumber : request.getMobileNumbers()) {
            if (mobileNumber == null || mobileNumber.trim().isEmpty()) {
                continue;
            }
            CustomerPhone phone = new CustomerPhone();
            phone.setCustomer(customer);
            phone.setMobileNumber(mobileNumber.trim());
            customer.getMobileNumbers().add(phone);
        }

        for (AddressRequest addressRequest : request.getAddresses()) {
            Address address = new Address();
            address.setCustomer(customer);
            address.setAddressLine1(addressRequest.getAddressLine1());
            address.setAddressLine2(addressRequest.getAddressLine2());
            address.setCity(loadCity(addressRequest.getCityId()));
            address.setCountry(loadCountry(addressRequest.getCountryId()));
            customer.getAddresses().add(address);
        }

        if (request.getFamilyMemberIds() != null && !request.getFamilyMemberIds().isEmpty()) {
            Set<Long> distinctIds = new HashSet<Long>(request.getFamilyMemberIds());
            for (Long familyId : distinctIds) {
                if (familyId == null || familyId.equals(customer.getId())) {
                    continue;
                }
                final Long resolvedFamilyId = familyId;
                Customer familyCustomer = customerRepository.findById(familyId)
                        .orElseThrow(() -> new NotFoundException("Family member not found: " + resolvedFamilyId));
                CustomerFamilyLink link = new CustomerFamilyLink();
                link.setOwnerCustomer(customer);
                link.setFamilyCustomer(familyCustomer);
                customer.getFamilyLinks().add(link);
            }
        }

    }

    private City loadCity(Long cityId) {
        return cityRepository.findById(cityId).orElseThrow(() -> new NotFoundException("City not found: " + cityId));
    }

    private Country loadCountry(Long countryId) {
        return countryRepository.findById(countryId).orElseThrow(() -> new NotFoundException("Country not found: " + countryId));
    }

    private CustomerResponse mapToResponse(Customer customer) {
        CustomerResponse response = new CustomerResponse();
        response.setId(customer.getId());
        response.setName(customer.getName());
        response.setDateOfBirth(customer.getDateOfBirth());
        response.setNicNumber(customer.getNicNumber());
        response.setCreatedAt(customer.getCreatedAt());
        response.setUpdatedAt(customer.getUpdatedAt());

        for (CustomerPhone phone : customer.getMobileNumbers()) {
            response.getMobileNumbers().add(phone.getMobileNumber());
        }

        for (Address address : customer.getAddresses()) {
            CustomerResponse.AddressView view = new CustomerResponse.AddressView();
            view.setId(address.getId());
            view.setAddressLine1(address.getAddressLine1());
            view.setAddressLine2(address.getAddressLine2());
            view.setCityId(address.getCity().getId());
            view.setCityName(address.getCity().getName());
            view.setCountryId(address.getCountry().getId());
            view.setCountryName(address.getCountry().getName());
            response.getAddresses().add(view);
        }

        for (CustomerFamilyLink familyLink : customer.getFamilyLinks()) {
            Customer family = familyLink.getFamilyCustomer();
            CustomerResponse.FamilyMemberView familyView = new CustomerResponse.FamilyMemberView();
            familyView.setId(family.getId());
            familyView.setName(family.getName());
            familyView.setNicNumber(family.getNicNumber());
            response.getFamilyMembers().add(familyView);
        }

        return response;
    }
}