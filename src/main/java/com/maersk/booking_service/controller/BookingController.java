package com.maersk.booking_service.controller;

import com.maersk.booking_service.model.BookingRequest;
import com.maersk.booking_service.model.BookingCreateRequest;
import com.maersk.booking_service.service.AvailabilityService;
import com.maersk.booking_service.service.BookingService;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Mono;
import jakarta.validation.Valid;
import org.springframework.validation.annotation.Validated;

import java.util.Map;

@RestController
@RequestMapping("/api/bookings")
@Validated
public class BookingController {

    private final AvailabilityService availabilityService;
    private final BookingService bookingService;

    public BookingController(AvailabilityService availabilityService, BookingService bookingService) {
        this.availabilityService = availabilityService;
        this.bookingService = bookingService;
    }

    @PostMapping("/check")
    public Mono<Map<String, Boolean>> checkAvailable(@Valid @RequestBody BookingRequest req) {
        return availabilityService.checkAvailable(req)
                .map(av -> Map.of("available", av));
    }

    @PostMapping
    public Mono<Map<String, String>> createBooking(@Valid @RequestBody BookingCreateRequest req) {
        return bookingService.saveBooking(req)
                .map(ref -> Map.of("bookingRef", ref));
    }
}

