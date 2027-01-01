package com.oz_coden.anachronism.locator;

import java.util.ArrayList;
import java.util.List;

public final class LocatorAcceptanceMain {
    private static final LocatorMark A = new LocatorMark(0xFFFFFF, 0, 0);
    private static final LocatorMark B = new LocatorMark(0xFF5555, -180, 1);

    private static void check(boolean value, String name) {
        if (!value) throw new AssertionError(name);
    }

    private static void rejected(Runnable action, String name) {
        try {
            action.run();
        } catch (IllegalArgumentException expected) {
            return;
        }
        throw new AssertionError(name);
    }

    public static void main(String[] args) throws InterruptedException {
        LocatorCache.clear();
        try {
            check(LocatorCache.current().isEmpty(), "initial");
            ArrayList<LocatorMark> input = new ArrayList<>(List.of(A));
            LocatorCache.replace(input);
            input.clear();
            check(LocatorCache.current().equals(List.of(A)), "defensive copy");
            try {
                LocatorCache.current().clear();
                throw new AssertionError("mutable snapshot");
            } catch (UnsupportedOperationException expected) {
                // Immutable published snapshot.
            }
            LocatorCache.replace(List.of(B));
            check(LocatorCache.current().equals(List.of(B)), "replace, not merge");
            LocatorCache.replace(List.of());
            check(LocatorCache.current().isEmpty(), "empty update clears immediately");
            for (int i = 0; i < 32; i++) input.add(A);
            LocatorCache.replace(input);
            check(LocatorCache.current().size() == 32, "32 marks");
            input.add(B);
            rejected(() -> LocatorCache.replace(input), "33 marks");
            check(LocatorCache.current().size() == 32, "invalid update changed cache");
            rejected(() -> new LocatorMark(0x1000000, 0, 0), "RGB overflow");
            rejected(() -> new LocatorMark(0, 180, 0), "bearing overflow");
            rejected(() -> new LocatorMark(0, -181, 0), "bearing underflow");
            rejected(() -> new LocatorMark(0, 0, 2), "elevation overflow");
            rejected(() -> new LocatorMark(0, 0, -2), "elevation underflow");
            LocatorCache.replace(List.of(A));
            Thread.sleep(1100);
            long start = System.nanoTime();
            LocatorCache.replace(List.of(B));
            Thread.sleep(1100);
            if (System.nanoTime() - start >= 2_000_000_000L) {
                throw new AssertionError("INCONCLUSIVE: scheduling delay; repeat timing test");
            }
            check(LocatorCache.current().equals(List.of(B)), "refresh did not reset lifetime");
            Thread.sleep(1100);
            check(LocatorCache.current().isEmpty(), "expired snapshot visible");
            LocatorCache.replace(List.of(A));
            LocatorCache.clear();
            check(LocatorCache.current().isEmpty(), "explicit clear");
        } finally {
            LocatorCache.clear();
        }
    }
}
