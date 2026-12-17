package lab3.price.service.search;

import java.util.List;
import lab3.price.service.Trip;

public record SearchResult(long count, List<Trip> topTrips) { }
