package com.maersk.booking_service.controller;

import com.maersk.booking_service.exception.GlobalErrorHandler;
import com.maersk.booking_service.model.BookingCreateRequest;
import com.maersk.booking_service.model.BookingRequest;
import com.maersk.booking_service.model.ContainerType;
import com.maersk.booking_service.service.AvailabilityService;
import com.maersk.booking_service.service.BookingService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.Mockito;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.reactive.server.WebTestClient;
import reactor.core.publisher.Mono;

import java.util.Map;

import static org.hamcrest.Matchers.*;

@ExtendWith(MockitoExtension.class)
class BookingControllerTest {

    private WebTestClient webTestClient;

    @Mock
    private AvailabilityService availabilityService;

    @Mock
    private BookingService bookingService;

    private BookingRequest checkReq;
    private BookingCreateRequest createReq;

    @BeforeEach
    void setUp() {
        checkReq = new BookingRequest(ContainerType.DRY, 20, "India", "Singapore", 5, null);
        createReq = new BookingCreateRequest(ContainerType.DRY, 20, "India", "Singapore", 5, "2020-10-12T13:53:09Z");
        BookingController controller = new BookingController(availabilityService, bookingService);

        webTestClient = WebTestClient.bindToController(controller)
                .controllerAdvice(new GlobalErrorHandler())
                .build();
    }

    // happy paths

    @Test
    void checkAvailable_true() {
        Mockito.when(availabilityService.checkAvailable(Mockito.any())).thenReturn(Mono.just(true));

        webTestClient.post().uri("/api/bookings/check")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of(
                        "containerType", "DRY",
                        "containerSize", 20,
                        "origin", "India",
                        "destination", "Singapore",
                        "quantity", 5
                ))
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.available").isEqualTo(true);
    }

    @Test
    void checkAvailable_false() {
        Mockito.when(availabilityService.checkAvailable(Mockito.any())).thenReturn(Mono.just(false));

        webTestClient.post().uri("/api/bookings/check")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of(
                        "containerType", "DRY",
                        "containerSize", 20,
                        "origin", "India",
                        "destination", "Singapore",
                        "quantity", 5
                ))
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.available").isEqualTo(false);
    }

    @Test
    void createBooking_success() {
        Mockito.when(bookingService.saveBooking(Mockito.any())).thenReturn(Mono.just("957000001"));

        webTestClient.post().uri("/api/bookings")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of(
                        "containerType", "DRY",
                        "containerSize", 20,
                        "origin", "India",
                        "destination", "Singapore",
                        "quantity", 5,
                        "timestamp", "2020-10-12T13:53:09Z"
                ))
                .exchange()
                .expectStatus().isOk()
                .expectBody()
                .jsonPath("$.bookingRef").isEqualTo("957000001");
    }


    // validations / bad payloads
    @Test
    void checkAvailable_invalidContainerSize_returns400() {
        // invalid containerSize (e.g. 15)
        webTestClient.post().uri("/api/bookings/check")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of(
                        "containerType", "DRY",
                        "containerSize", 15,    // invalid value
                        "origin", "India",
                        "destination", "Singapore",
                        "quantity", 5
                ))
                .exchange()
                .expectStatus().isBadRequest()
                .expectBody()
                .jsonPath("$.message").exists();
    }

    @Test
    void createBooking_missingField_returns400() {
        // missing destination
        webTestClient.post().uri("/api/bookings")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of(
                        "containerType", "DRY",
                        "containerSize", 20,
                        "origin", "India",
                        "quantity", 5,
                        "timestamp", "2020-10-12T13:53:09Z"
                ))
                .exchange()
                .expectStatus().isBadRequest()
                .expectBody()
                .jsonPath("$.message").exists();
    }

    @Test
    void createBooking_invalidTimestamp_returns400() {
        // invalid timestamp format
        webTestClient.post().uri("/api/bookings")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of(
                        "containerType", "DRY",
                        "containerSize", 20,
                        "origin", "India",
                        "destination", "Singapore",
                        "quantity", 5,
                        "timestamp", "not-a-timestamp"
                ))
                .exchange()
                .expectStatus().isBadRequest()
                .expectBody()
                .jsonPath("$.message").exists();
    }

    // ---------- error mapping from service layer ----------

    @Test
    void createBooking_dbError_returns500_andFriendlyMessage() {
        Mockito.when(bookingService.saveBooking(Mockito.any()))
                .thenReturn(Mono.error(new BookingService.BookingStorageException("db failed", new RuntimeException("mongo"))));

        webTestClient.post().uri("/api/bookings")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of(
                        "containerType", "DRY",
                        "containerSize", 20,
                        "origin", "India",
                        "destination", "Singapore",
                        "quantity", 5,
                        "timestamp", "2020-10-12T13:53:09Z"
                ))
                .exchange()
                .expectStatus().is5xxServerError()
                .expectBody()
                .jsonPath("$.message").isEqualTo("Sorry there was a problem processing your request");
    }

    @Test
    void checkAvailable_serviceThrows_returns500_withFriendlyMessage() {
        // the GlobalErrorHandler should map it to a friendly 500.
        Mockito.when(availabilityService.checkAvailable(Mockito.any()))
                .thenReturn(Mono.error(new RuntimeException("remote down")));

        webTestClient.post().uri("/api/bookings/check")
                .contentType(MediaType.APPLICATION_JSON)
                .bodyValue(Map.of(
                        "containerType", "DRY",
                        "containerSize", 20,
                        "origin", "India",
                        "destination", "Singapore",
                        "quantity", 5
                ))
                .exchange()
                .expectStatus().is5xxServerError()
                .expectBody()
                .jsonPath("$.message").value(allOf(notNullValue(), containsString("Sorry")));
    }
}
