package lab3;

import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.LongAdder;

/**
 * Optional diagnostics per unique key, including warm-up. Read only after worker shutdown.
 */
final class LoadStats {
    private final LongAdder tasks = new LongAdder();
    private final LongAdder queue = new LongAdder();
    private final LongAdder busy = new LongAdder();
    private final LongAdder expired = new LongAdder();
    private final ConcurrentHashMap<String, LongAdder> waits = new ConcurrentHashMap<>();

    void record(String airline, long queued, long started, long acquired, long end) {
        tasks.increment();
        queue.add(started - queued);
        busy.add(end - started);
        if (acquired == 0) expired.increment();
        waits.computeIfAbsent(airline, _ -> new LongAdder()).add((acquired == 0 ? end : acquired) - started);
    }

    void print() {
        long count = tasks.sum();
        double divisor = Math.max(1, count) * 1e6;
        System.out.printf(Locale.ROOT, "tasks=%d queueMs=%.3f busyMs=%.3f expired=%d%n", count, queue.sum() / divisor, busy.sum() / divisor, expired.sum());
        waits.forEach((airline, ns) -> System.out.printf(Locale.ROOT, "waitMs %s %.3f%n", airline, ns.sum() / 1e6));
    }
}
