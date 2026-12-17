package lab3.price.service.search;

import java.util.Arrays;
import java.util.Objects;
import lab3.Schedule;

public final class FlightIndex {
    private final Schedule schedule;
    private final int airportCount;
    private final int[] airportOffsets;
    private final int[] pairOffsets;
    private final int[] airportFlights;
    private final int[] pairFlights;

    public FlightIndex(Schedule schedule) {
        this.schedule = Objects.requireNonNull(schedule, "schedule");
        airportCount = schedule.nAirports;
        if (airportCount < 0 || schedule.nFlights < 0) {
            throw new IllegalArgumentException("negative schedule size");
        }
        long pairCount = (long) airportCount * airportCount;
        if (pairCount >= Integer.MAX_VALUE) {
            throw new IllegalArgumentException("too many airport pairs");
        }

        airportOffsets = new int[airportCount + 1];
        pairOffsets = new int[(int) pairCount + 1];
        airportFlights = new int[schedule.nFlights];
        pairFlights = new int[schedule.nFlights];

        for (int id = 0; id < schedule.nFlights; id++) {
            int from = schedule.from(id);
            int to = schedule.to(id);
            if (from >= airportCount || to >= airportCount) {
                throw new IllegalArgumentException("invalid airport in flight " + id);
            }
            airportOffsets[from + 1]++;
            pairOffsets[from * airportCount + to + 1]++;
        }
        prefixSum(airportOffsets);
        prefixSum(pairOffsets);

        int[] airportCursor = airportOffsets.clone();
        int[] pairCursor = pairOffsets.clone();
        for (int id = 0; id < schedule.nFlights; id++) {
            int from = schedule.from(id);
            int pair = from * airportCount + schedule.to(id);
            airportFlights[airportCursor[from]++] = id;
            pairFlights[pairCursor[pair]++] = id;
        }

        long[] keys = new long[schedule.nFlights];
        sortGroups(airportFlights, airportOffsets, keys);
        sortGroups(pairFlights, pairOffsets, keys);
    }

    public int airportLowerBound(int from, long minute) {
        checkAirport(from);
        return lowerBound(airportFlights, airportOffsets[from], airportOffsets[from + 1], minute);
    }

    public int pairLowerBound(int from, int to, long minute) {
        int pair = pairIndex(from, to);
        return lowerBound(pairFlights, pairOffsets[pair], pairOffsets[pair + 1], minute);
    }

    public int airportFlightId(int position) {
        return airportFlights[position];
    }

    public int pairFlightId(int position) {
        return pairFlights[position];
    }

    private int pairIndex(int from, int to) {
        checkAirport(from);
        checkAirport(to);
        return from * airportCount + to;
    }

    private void checkAirport(int airport) {
        if (airport < 0 || airport >= airportCount) {
            throw new IndexOutOfBoundsException("airport ID: " + airport);
        }
    }

    private static void prefixSum(int[] offsets) {
        for (int i = 1; i < offsets.length; i++) {
            offsets[i] += offsets[i - 1];
        }
    }

    private void sortGroups(int[] flights, int[] offsets, long[] keys) {
        for (int i = 0; i < flights.length; i++) {
            int id = flights[i];
            keys[i] = ((long) schedule.dep(id) << 32) | (id & 0xffffffffL);
        }
        for (int group = 0; group + 1 < offsets.length; group++) {
            Arrays.sort(keys, offsets[group], offsets[group + 1]);
        }
        for (int i = 0; i < flights.length; i++) {
            flights[i] = (int) keys[i];
        }
    }

    private int lowerBound(int[] flights, int start, int end, long minute) {
        int left = start;
        int right = end;
        while (left < right) {
            int middle = left + ((right - left) >>> 1);
            if (schedule.dep(flights[middle]) < minute) {
                left = middle + 1;
            } else {
                right = middle;
            }
        }
        return left;
    }
}
