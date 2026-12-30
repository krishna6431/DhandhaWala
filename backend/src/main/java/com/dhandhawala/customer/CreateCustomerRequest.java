package com.dhandhawala.customer;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

public record CreateCustomerRequest(
        @NotBlank @Size(max = 160) String name,
        @NotBlank @Pattern(regexp = "\\+?[0-9][0-9 -]{9,14}",
                message = "phone must be a valid mobile number") String phone,
        @PositiveOrZero long openingDuePaise) {
}
