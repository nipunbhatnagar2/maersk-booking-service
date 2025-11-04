package com.maersk.booking_service.model;

import jakarta.validation.constraints.*;

public record BookingCreateRequest(

        @NotNull
        ContainerType containerType,

        @NotNull
        Integer containerSize,

        @NotBlank @Size(min = 5, max = 20)
        String origin,

        @NotBlank @Size(min = 5, max = 20)
        String destination,

        @NotNull @Min(1) @Max(100)
        Integer quantity,

        @NotBlank
        @Pattern(regexp = "\\d{4}-[01]\\d-[0-3]\\dT[0-2]\\d:[0-5]\\d:[0-5]\\dZ")
        String timestamp
) {
    @AssertTrue(message = "containerSize must be 20 or 40")
    public boolean isValidContainerSize() {
        return containerSize != null && (containerSize == 20 || containerSize == 40);
    }
}
