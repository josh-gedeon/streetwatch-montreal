package ca.streetwatch;

import java.time.Instant;
import java.util.Optional;

/** A permit request; id and number are opaque, case-sensitive source strings. */
public record Permit(String id, String number, String borough,
                     Instant startsAt, Instant endsAt, Optional<Instant> sourceLoadDate,
                     String status, String reason) {
}
