package com.maersk.booking_service.service;

import com.maersk.booking_service.model.BookingCreateRequest;
import com.maersk.booking_service.model.BookingEntity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.data.mongodb.core.ReactiveMongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.query.Criteria;
import reactor.core.publisher.Mono;

import java.time.Instant;
import java.time.format.DateTimeParseException;

@Service
public class BookingService {
    private static final Logger log = LoggerFactory.getLogger(BookingService.class);

    private static final String COUNTER_ID = "booking_ref";
    private static final String COUNTERS_COLLECTION = "counters";
    private static final long BASE = 957000000L;

    private final ReactiveMongoTemplate template;

    public BookingService(ReactiveMongoTemplate template) {
        this.template = template;
    }

    public Mono<String> saveBooking(BookingCreateRequest req) {
        
        Instant ts;

        try {
            ts = Instant.parse(req.timestamp());
        } catch (DateTimeParseException | NullPointerException ex) {
            log.warn("Invalid timestamp provided: {}", req.timestamp(), ex);
            return Mono.error(new BookingStorageException("Sorry there was a problem processing your request", ex));
        }

        // Build entity (bookingRef set after seq obtained)
        BookingEntity entity = new BookingEntity();
        entity.setContainerType(req.containerType().name());
        entity.setContainerSize(req.containerSize());
        entity.setOrigin(req.origin());
        entity.setDestination(req.destination());
        entity.setQuantity(req.quantity());
        entity.setTimestamp(ts);

        // findAndModify on explicit counters collection (upsert + returnNew)
        Query q = Query.query(Criteria.where("_id").is(COUNTER_ID));
        //increment seq
        Update u = new Update().inc("seq", 1);
        //return new document and upsert if not found
        FindAndModifyOptions opts = FindAndModifyOptions.options().returnNew(true).upsert(true);

        return template.findAndModify(q, u, opts, Sequence.class, COUNTERS_COLLECTION)
                .flatMap(seqDoc -> {
                    if (seqDoc == null) {
                        return Mono.error(new BookingStorageException("Sorry there was a problem processing your request", null));
                    }
                    long seqVal = seqDoc.getSeq();
                    String bookingRef = String.valueOf(BASE + seqVal);
                    entity.setBookingRef(bookingRef);
                    return template.insert(entity)
                            .map(saved -> {
                                log.info("Saved booking with ref {}", bookingRef);
                                return bookingRef;
                            });
                })
                .onErrorMap(ex -> {
                    // throwing 500
                    if (ex instanceof BookingStorageException) return ex;
                    return new BookingStorageException("Sorry there was a problem processing your request", ex);
                });
    }

    public static class Sequence {
        private long seq;
        public long getSeq() { return seq; }
        public void setSeq(long seq) { this.seq = seq; }
    }

    public static class BookingStorageException extends RuntimeException {
        public BookingStorageException(String message, Throwable cause) { super(message, cause); }
    }
}
