package com.maersk.booking_service.service;

import com.maersk.booking_service.model.BookingRequest;
import com.maersk.booking_service.model.ContainerType;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.reactive.function.client.ClientRequest;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.ExchangeFunction;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.net.URI;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Objects;

class AvailabilityServiceTest {

    private static BookingRequest sampleReq() {
        return new BookingRequest(ContainerType.DRY, 20, "India", "Singapore", 5, null);
    }

    private static ClientResponse json(int status, String json) {
        return ClientResponse.create(HttpStatus.valueOf(status))
                .header("Content-Type", MediaType.APPLICATION_JSON_VALUE)
                .body(json)
                .build();
    }

    private AvailabilityService buildService(StubExchange stub) {
        WebClient.Builder builder = WebClient.builder().exchangeFunction(stub);
        // stubbing response
        return new AvailabilityService(builder, "http://example.com/check");
    }

    @Test
    void returnsTrueWhenAvailableSpacePositive() {
        StubExchange stub = new StubExchange();
        stub.enqueue(json(200, "{\"availableSpace\":3}"));

        AvailabilityService svc = buildService(stub);

        StepVerifier.create(svc.checkAvailable(sampleReq()))
                .expectNext(true)
                .verifyComplete();

        // Verify method and URL used by service
        ClientRequest req = Objects.requireNonNull(stub.lastRequest());
        assert req.method().name().equals("POST");
        URI uri = req.url();
        assert uri.toString().equals("http://example.com/check");
    }

    @Test
    void returnsFalseWhenAvailableSpaceZero() {
        StubExchange stub = new StubExchange();
        stub.enqueue(json(200, "{\"availableSpace\":0}"));

        AvailabilityService svc = buildService(stub);

        StepVerifier.create(svc.checkAvailable(sampleReq()))
                .expectNext(false)
                .verifyComplete();

        ClientRequest req = Objects.requireNonNull(stub.lastRequest());
        assert req.method().name().equals("POST");
    }

    @Test
    void onErrorsFallsBackToFalse_withRetries() {
        StubExchange stub = new StubExchange();
        stub.enqueue(json(500, "{}"));
        stub.enqueue(json(500, "{}"));
        stub.enqueue(json(500, "{}"));

        AvailabilityService svc = buildService(stub);

        StepVerifier.create(svc.checkAvailable(sampleReq()))
                .expectNext(false)
                .verifyComplete();

        // count set to 4 due to mock test - exchange
        // retry happening 3 times as expected
        assert stub.callCount() == 4;
    }

    private static class StubExchange implements ExchangeFunction {
        private final Deque<ClientResponse> scripted = new ArrayDeque<>();
        private int calls = 0;
        private ClientRequest lastRequest;

        void enqueue(ClientResponse response) {
            scripted.add(response);
        }

        int callCount() {
            return calls;
        }

        ClientRequest lastRequest() {
            return lastRequest;
        }

        @Override
        public Mono<ClientResponse> exchange(ClientRequest request) {
            this.calls++;
            this.lastRequest = request;
            ClientResponse next = scripted.pollFirst();
            if (next == null) {
                return Mono.error(new IllegalStateException("No scripted response available"));
            }
            return Mono.just(next);
        }
    }
}
