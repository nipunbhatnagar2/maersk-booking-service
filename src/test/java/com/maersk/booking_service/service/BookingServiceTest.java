package com.maersk.booking_service.service;

import com.maersk.booking_service.model.BookingEntity;
import com.maersk.booking_service.model.BookingCreateRequest;
import com.maersk.booking_service.model.ContainerType;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.springframework.data.mongodb.core.ReactiveMongoTemplate;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.time.Instant;

class BookingServiceTest {

    private ReactiveMongoTemplate template;
    private BookingService bookingService;

    @BeforeEach
    void setUp() {
        template = Mockito.mock(ReactiveMongoTemplate.class);
        bookingService = new BookingService(template);
    }

    @Test
    void saveBooking_success() {
        BookingService.Sequence seq = new BookingService.Sequence();
        seq.setSeq(1L);
        Mockito.when(template.findAndModify(Mockito.any(Query.class), Mockito.any(Update.class), Mockito.any(FindAndModifyOptions.class), Mockito.eq(BookingService.Sequence.class), Mockito.eq("counters")))
                .thenReturn(Mono.just(seq));
        Mockito.when(template.insert(Mockito.any(BookingEntity.class))).thenAnswer(inv -> {
            BookingEntity e = inv.getArgument(0);
            return Mono.just(e);
        });

        BookingCreateRequest req = new BookingCreateRequest(ContainerType.DRY, 20, "India", "Singapore", 5, "2020-10-12T13:53:09Z");

        StepVerifier.create(bookingService.saveBooking(req))
                .expectNext("957000001")
                .verifyComplete();

        ArgumentCaptor<BookingEntity> captor = ArgumentCaptor.forClass(BookingEntity.class);
        Mockito.verify(template).insert(captor.capture());
        BookingEntity saved = captor.getValue();
        assert saved.getBookingRef().equals("957000001");
        assert saved.getContainerType().equals("DRY");
        assert saved.getContainerSize().equals(20);
        assert saved.getOrigin().equals("India");
        assert saved.getDestination().equals("Singapore");
        assert saved.getQuantity().equals(5);
        assert saved.getTimestamp().equals(Instant.parse("2020-10-12T13:53:09Z"));
    }

    @Test
    void saveBooking_dbError_isMappedToBusinessException() {
        BookingService.Sequence seq = new BookingService.Sequence();
        seq.setSeq(1L);
        Mockito.when(template.findAndModify(Mockito.any(Query.class), Mockito.any(Update.class), Mockito.any(FindAndModifyOptions.class), Mockito.eq(BookingService.Sequence.class), Mockito.eq("counters")))
                .thenReturn(Mono.just(seq));
        Mockito.when(template.insert(Mockito.any(BookingEntity.class)))
                .thenReturn(Mono.error(new RuntimeException("mongo down")));

        BookingCreateRequest req = new BookingCreateRequest(ContainerType.DRY, 20, "India", "Singapore", 5, "2020-10-12T13:53:09Z");

        StepVerifier.create(bookingService.saveBooking(req))
                .expectError(BookingService.BookingStorageException.class)
                .verify();
    }

    @Test
    void saveBooking_counterError_isMappedToBusinessException() {
        // counter (findAndModify) fails
        Mockito.when(template.findAndModify(Mockito.any(Query.class), Mockito.any(Update.class), Mockito.any(FindAndModifyOptions.class), Mockito.eq(BookingService.Sequence.class), Mockito.eq("counters")))
                .thenReturn(Mono.error(new RuntimeException("seq failure")));

        BookingCreateRequest req = new BookingCreateRequest(ContainerType.DRY, 20, "India", "Singapore", 5, "2020-10-12T13:53:09Z");

        StepVerifier.create(bookingService.saveBooking(req))
                .expectError(BookingService.BookingStorageException.class)
                .verify();

        Mockito.verify(template, Mockito.never()).insert(Mockito.any(BookingEntity.class));
    }

    @Test
    void saveBooking_invalidTimestamp_isMappedToBusinessException() {
        Mockito.when(template.findAndModify(Mockito.any(Query.class), Mockito.any(Update.class), Mockito.any(FindAndModifyOptions.class), Mockito.eq(BookingService.Sequence.class), Mockito.eq("counters")))
                .thenReturn(Mono.error(new IllegalStateException("should not be called")));

        BookingCreateRequest req = new BookingCreateRequest(ContainerType.DRY, 20, "India", "Singapore", 5, "not-a-timestamp");

        StepVerifier.create(bookingService.saveBooking(req))
                .expectError(BookingService.BookingStorageException.class)
                .verify();

        Mockito.verify(template, Mockito.never()).insert(Mockito.any(BookingEntity.class));
    }

    @Test
    void saveBooking_nullTimestamp_isMappedToBusinessException() {
        // timestamp is null; sequence shouldn't be called
        Mockito.when(template.findAndModify(Mockito.any(Query.class), Mockito.any(Update.class), Mockito.any(FindAndModifyOptions.class), Mockito.eq(BookingService.Sequence.class), Mockito.eq("counters")))
                .thenReturn(Mono.error(new IllegalStateException("should not be called")));

        BookingCreateRequest req = new BookingCreateRequest(ContainerType.DRY, 20, "India", "Singapore", 5, null);

        StepVerifier.create(bookingService.saveBooking(req))
                .expectError(BookingService.BookingStorageException.class)
                .verify();

        Mockito.verify(template, Mockito.never()).insert(Mockito.any(BookingEntity.class));
    }

    @Test
    void saveBooking_invokesCounterAndInsertsOnce() {
        BookingService.Sequence seq = new BookingService.Sequence();
        seq.setSeq(5L);
        Mockito.when(template.findAndModify(Mockito.any(Query.class), Mockito.any(Update.class), Mockito.any(FindAndModifyOptions.class), Mockito.eq(BookingService.Sequence.class), Mockito.eq("counters")))
                .thenReturn(Mono.just(seq));
        Mockito.when(template.insert(Mockito.any(BookingEntity.class))).thenAnswer(inv -> Mono.just(inv.getArgument(0)));

        BookingCreateRequest req = new BookingCreateRequest(ContainerType.DRY, 40, "Mumbai", "LA      ", 1, "2020-10-12T13:53:09Z");

        StepVerifier.create(bookingService.saveBooking(req))
                .expectNext("957000005")
                .verifyComplete();

        Mockito.verify(template, Mockito.times(1)).findAndModify(Mockito.any(Query.class), Mockito.any(Update.class), Mockito.any(FindAndModifyOptions.class), Mockito.eq(BookingService.Sequence.class), Mockito.eq("counters"));
        Mockito.verify(template, Mockito.times(1)).insert(Mockito.any(BookingEntity.class));
    }


}
