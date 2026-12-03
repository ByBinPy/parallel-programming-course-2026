package lab3.price.service;

import java.util.ArrayList;
import java.util.List;

public class Trip implements Comparable<Trip> {
    private final List<Flight> route = new ArrayList<>();
    private long fullPrice = 0;
    private long departureAt = 0;
    private long arrivedAt = 0;

    public Trip addFlight(Flight flight) {
        fullPrice += flight.price();
        if (route.isEmpty()) {
            departureAt = flight.dep();
        }
        arrivedAt = flight.arr();
        route.add(flight);
        return this;
    }

    public long getDuration() {
        return arrivedAt - departureAt;
    }

    public long getPrice() {
        return fullPrice;
    }

    public Flight getLastFlight() {
        return route.getLast();
    }

    public boolean containsDepartureAirport(int departureAirportId) {
        for (Flight flight : route) {
            if (flight.fromId() == departureAirportId) {
                return true;
            }
        }
        return false;
    }

    public int getFlightCount() {
        return route.size();
    }


    @Override
    public int compareTo(Trip other) {
        int byPrice = Long.compare(this.fullPrice, other.fullPrice);
        if (byPrice != 0) {
            return byPrice;
        }

        int byDuration = Long.compare(this.getDuration(), other.getDuration());
        if (byDuration != 0) {
            return byDuration;
        }

        int commonLength = Math.min(this.route.size(), other.route.size());

        for (int i = 0; i < commonLength; i++) {
            int byFlightId = Integer.compare(
                    this.route.get(i).flightId(),
                    other.route.get(i).flightId()
            );

            if (byFlightId != 0) {
                return byFlightId;
            }
        }

        return Integer.compare(this.route.size(), other.route.size());
    }

    public Trip copy() {
        Trip copy = new Trip();

        for (Flight flight : route) {
            copy.addFlight(flight);
        }

        return copy;
    }

    @Override
    public String toString() {
        return fullPrice + " " + getDuration() + " " + String.join("-", route.stream().map(Flight::flightId).map(Object::toString).toList());
    }
}
