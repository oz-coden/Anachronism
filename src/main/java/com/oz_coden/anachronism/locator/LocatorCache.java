package com.oz_coden.anachronism.locator;

import java.util.List;
import java.util.Objects;
import java.util.concurrent.TimeUnit;

/**
 * Client-main-thread-only snapshot storage. Expiration uses monotonic
 * elapsed time rather than game ticks, including while the game is paused.
 */
public final class LocatorCache {
    private static final long LIFETIME_NANOS = TimeUnit.SECONDS.toNanos(2);

    private static List<LocatorMark> snapshot = List.of();
    private static long receivedAtNanos;

    private LocatorCache() {
    }

    public static void replace(List<LocatorMark> marks) {
        Objects.requireNonNull(marks, "marks");
        if (marks.size() > LocatorMark.MAX_MARKS) {
            throw new IllegalArgumentException("Too many locator marks");
        }

        List<LocatorMark> immutable = List.copyOf(marks);
        if (immutable.size() > LocatorMark.MAX_MARKS) {
            throw new IllegalArgumentException("Too many locator marks");
        }

        if (immutable.isEmpty()) {
            clear();
            return;
        }

        snapshot = immutable;
        receivedAtNanos = System.nanoTime();
    }

    public static void clear() {
        snapshot = List.of();
        receivedAtNanos = 0L;
    }

    public static List<LocatorMark> current() {
        if (!snapshot.isEmpty()
                && System.nanoTime() - receivedAtNanos >= LIFETIME_NANOS) {
            clear();
        }
        return snapshot;
    }
}
