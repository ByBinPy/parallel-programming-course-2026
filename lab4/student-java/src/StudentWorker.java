import java.io.IOException;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Optional;
import java.util.regex.Pattern;

final class StudentWorker {
    private static final int COMBINER_LEVEL = 2;
    private static final int DEDUPLICATION_LEVEL = 4;
    private static final int BATCH_SIZE = 128;
    private static final int RETRY_DELAY_MS = 5;
    private static final Pattern AMOUNT = Pattern.compile("[0-9]+");

    private StudentWorker() {}

    private enum Status {
        PAID, PENDING, CANCELLED
    }

    private record Order(String id, String category, long amount, Status status) {
        static Optional<Order> parse(String row) {
            String[] fields = row.split(",", -1);
            if (fields.length != 4 || fields[0].isBlank() || fields[1].isBlank()
                    || !AMOUNT.matcher(fields[2]).matches()) {
                return Optional.empty();
            }
            try {
                long amount = Long.parseLong(fields[2]);
                Status status = Status.valueOf(fields[3]);
                return Optional.of(new Order(fields[0], fields[1], amount, status));
            } catch (IllegalArgumentException invalidField) {
                return Optional.empty();
            }
        }
    }

    static int partition(String category, int partitions) {
        int hash = category.hashCode();
        return Math.floorMod(hash ^ (hash >>> 16), partitions);
    }

    static void map(Broker.Chunk chunk, int partitions, int level, Broker broker) throws IOException {
        var sums = new HashMap<String, Long>();
        for (String row : chunk.rows()) {
            var parsed = Order.parse(row);
            if (parsed.isEmpty()) {
                broker.dlq(row);
                continue;
            }
            Order order = parsed.get();
            if (order.status() != Status.PAID) {
                continue;
            }
            String category = order.category();
            if (level >= COMBINER_LEVEL) {
                sums.merge(category, order.amount(), Math::addExact);
            } else {
                broker.append(partition(category, partitions), order.id(), category, order.amount());
            }
        }
        for (var entry : sums.entrySet()) {
            String category = entry.getKey();
            String key = chunk.id() + ":" + category;
            broker.append(partition(category, partitions), key, category, entry.getValue());
        }
        broker.ack(chunk.tag());
    }

    static void reduce(int partition, int level, Broker broker) throws IOException, InterruptedException {
        var totals = new HashMap<String, Long>();
        var seen = new HashSet<String>();
        int offset = broker.offset(partition);
        while (true) {
            var batch = broker.read(partition, offset, BATCH_SIZE);
            if (batch.state() == Broker.State.EOF) {
                break;
            }
            if (batch.state() == Broker.State.WAIT) {
                Thread.sleep(RETRY_DELAY_MS);
                continue;
            }
            for (var record : batch.records()) {
                if (level < DEDUPLICATION_LEVEL || seen.add(record.key())) {
                    totals.merge(record.category(), record.value(), Math::addExact);
                }
                offset = record.offset() + 1;
            }
            broker.commit(partition, offset);
        }
        for (var entry : totals.entrySet()) {
            if (entry.getValue() != 0) {
                broker.result(partition, entry.getKey(), entry.getValue());
            }
        }
    }
}
