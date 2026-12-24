package io.github.novitanurmalasari.erp.customer;

import java.util.UUID;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public final class CustomerDtos {

    private CustomerDtos() {
    }

    public record CustomerRequest(
            @NotBlank @Size(max = 150) String name,
            @Email @Size(max = 254) String email,
            @Size(max = 30) @Pattern(regexp = "[+0-9 ()-]*", message = "digits, spaces, +, ( ) and - only") String phone,
            @Size(max = 500) String address,
            /** Required when updating: the version the client loaded. Ignored when creating. */
            Long version) {
    }

    public record CustomerResponse(UUID id, String name, String email, String phone, String address, long version) {

        public static CustomerResponse from(Customer customer) {
            return new CustomerResponse(customer.getId(), customer.getName(), customer.getEmail(),
                    customer.getPhone(), customer.getAddress(), customer.getVersion());
        }
    }
}
