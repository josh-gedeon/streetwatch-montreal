package ca.streetwatch;

/** One source observation, NOT a uniquely identified impact entity. */
public record StreetImpact(String permitId, String sourceStreetId, String streetName,
                           String fromStreet, String toStreet, String roadImpact,
                           String sidewalkImpact, String bikePathImpact,
                           long sourceRecord) {
    /** Exact cell values for matching equal observations, never a unique impact ID. */
    public record ObservationKey(String permitId, String sourceStreetId, String streetName,
                                 String fromStreet, String toStreet, String roadImpact,
                                 String sidewalkImpact, String bikePathImpact) { }
}
