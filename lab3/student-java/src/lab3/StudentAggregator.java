package lab3;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;

import static lab3.Answer.RouteResult;

/** Blocking version. Each worker handles one unique price key at a time. */
public class StudentAggregator implements Aggregator {
    private final AirlineClient client;
    private final ExecutorService workers;
    private final Map<String, Semaphore> limits = new HashMap<>();
    private final long reserveNanos;
    private final int retries;
    private final LoadStats stats;

    public StudentAggregator(Kit kit) {
        this(kit, Executors.newFixedThreadPool(kit.intOption("pool", 200)));
    }

    protected StudentAggregator(Kit kit, ExecutorService workers) {
        this.workers = workers;
        client = kit.client();
        stats = kit.intOption("stats", 0) == 1 ? new LoadStats() : null;
        kit.limits().forEach((airline, limit) -> limits.put(airline, new Semaphore(limit)));
        reserveNanos = TimeUnit.MILLISECONDS.toNanos(kit.intOption("reserveMs", 10));
        retries = kit.intOption("retries", 1);
        if (reserveNanos < 0 || retries < 0) throw new IllegalArgumentException("Negative reserve or retries");
    }

    @Override
    public CompletableFuture<Answer> search(Search search) {
        Map<PriceKey, CompletableFuture<PriceResult>> calls = new HashMap<>();
        for (Search.Route route : search.routes()) {
            for (Flight flight : route.flights()) {
                calls.computeIfAbsent(flight.priceKey(), key -> {
                    long queued = System.nanoTime();
                    return CompletableFuture.supplyAsync(() -> request(search, key, queued), workers);
                });
            }
        }

        return CompletableFuture.allOf(calls.values().toArray(CompletableFuture[]::new))
                .thenApply(ignored -> Answer.of(search, search.routes().stream()
                        .map(route -> price(route, calls)).toList()));
    }

    private PriceResult request(Search search, PriceKey key, long queued) {
        long started = System.nanoTime();
        long acquired = 0;
        Semaphore slots = limits.get(key.airline());
        try {
            long wait = search.remainingNanos() - reserveNanos;
            if (wait <= 0 || !slots.tryAcquire(wait, TimeUnit.NANOSECONDS)) return PriceResult.TIMEOUT;
            acquired = System.nanoTime();
            try {
                for (int attempt = 0; ; attempt++) {
                    long left = search.remainingNanos() - reserveNanos;
                    if (left <= 0) return PriceResult.TIMEOUT;
                    PriceResult result = client.get(key, search.id(), Duration.ofNanos(left));
                    if (result.kind() != PriceResult.Kind.ERR || attempt >= retries) return result;
                }
            } finally {
                slots.release();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return PriceResult.TIMEOUT;
        } finally {
            if (stats != null) stats.record(key.airline(), queued, started, acquired, System.nanoTime());
        }
    }

    private static RouteResult price(Search.Route route, Map<PriceKey, CompletableFuture<PriceResult>> calls) {
        int total = 0;
        boolean missing = false;
        for (Flight flight : route.flights()) {
            PriceResult result = calls.get(flight.priceKey()).join();
            if (!result.ok()) {
                missing = true;
                continue;
            }
            int price = result.priceOf(flight.id());
            if (price < 0) return RouteResult.NO_SEATS;
            total += price;
        }
        return missing ? RouteResult.UNPRICED : RouteResult.priced(total);
    }

    @Override
    public void close() {
        workers.close();
        if (stats != null) stats.print();
    }
}
