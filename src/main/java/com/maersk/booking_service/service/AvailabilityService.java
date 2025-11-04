package com.maersk.booking_service.service;

import com.maersk.booking_service.model.BookingRequest;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;
import reactor.util.retry.Retry;

import java.time.Duration;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;

@Service
public class AvailabilityService {
    private static final Logger log = LoggerFactory.getLogger(AvailabilityService.class);
    private final WebClient webClient;
    private final String checkAvailableUrl;

    public AvailabilityService(WebClient.Builder webClientBuilder,
                               @Value("${maersk.external.check-available-url}") String checkAvailableUrl) {
        this.webClient = webClientBuilder.build();
        this.checkAvailableUrl = checkAvailableUrl;
    }

    public Mono<Boolean> checkAvailable(BookingRequest req) {
        //webclient call to external service
        return webClient.post()
                .uri(checkAvailableUrl)
                .bodyValue(Map.of(
                        "containerType", req.containerType().name(),
                        "containerSize", req.containerSize(),
                        "origin", req.origin(),
                        "destination", req.destination(),
                        "quantity", req.quantity()
                ))
                .retrieve()
                .bodyToMono(AvailabilityResponse.class)
                //retry 3 times with backoff
                .retryWhen(Retry.backoff(3, Duration.ofMillis(200))
                        .filter(throwable -> {
                            log.warn("Retrying due to {}", throwable.toString());
                            return true;
                        }))
                .onErrorResume(ex -> {
                    log.error("External availability check failed: {}", ex.toString());
                    return Mono.just(new AvailabilityResponse(0));
                })
                .map(resp -> resp.availableSpace > 0);
    }

    private static class AvailabilityResponse {
        public int availableSpace;

        public AvailabilityResponse(int availableSpace) {
            this.availableSpace = availableSpace;
        }

        public AvailabilityResponse() {
        }
    }
}

