package io.github.novitanurmalasari.erp.customer;

import java.time.Clock;
import java.util.UUID;

import io.github.novitanurmalasari.erp.common.BusinessException;
import io.github.novitanurmalasari.erp.common.Versions;
import io.github.novitanurmalasari.erp.common.PageResponse;
import io.github.novitanurmalasari.erp.customer.CustomerDtos.CustomerRequest;
import io.github.novitanurmalasari.erp.customer.CustomerDtos.CustomerResponse;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CustomerService {

    private final CustomerRepository customers;
    private final Clock clock;

    CustomerService(CustomerRepository customers, Clock clock) {
        this.customers = customers;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public PageResponse<CustomerResponse> list(String search, int page, int size) {
        return PageResponse.of(customers.search(search == null ? "" : search.strip(),
                PageRequest.of(page, size, Sort.by("name"))), CustomerResponse::from);
    }

    @Transactional(readOnly = true)
    public CustomerResponse get(UUID id) {
        return CustomerResponse.from(find(id));
    }

    @Transactional
    public CustomerResponse create(CustomerRequest request) {
        Customer customer = new Customer(request.name().strip(), blankToNull(request.email()),
                blankToNull(request.phone()), blankToNull(request.address()), clock.instant());
        return CustomerResponse.from(customers.save(customer));
    }

    @Transactional
    public CustomerResponse update(UUID id, CustomerRequest request) {
        Customer customer = find(id);
        Versions.require(request.version(), customer.getVersion());
        customer.update(request.name().strip(), blankToNull(request.email()), blankToNull(request.phone()),
                blankToNull(request.address()), clock.instant());
        return CustomerResponse.from(customer);
    }

    public Customer find(UUID id) {
        return customers.findById(id).orElseThrow(() -> BusinessException.notFound("customer", id));
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
