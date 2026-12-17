package lab3;

import java.util.concurrent.Executors;

/** A virtual thread per price request, with the same airline limits and deadlines. */
public final class VirtualThreadAggregator extends StudentAggregator {
    public VirtualThreadAggregator(Kit kit) {
        super(kit, Executors.newVirtualThreadPerTaskExecutor());
    }
}
