package com.oz_coden.anachronism.locator;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public final class LocatorRegression {
    private static final LocatorMark A = new LocatorMark(0, -180, -1);
    private static final LocatorMark B = new LocatorMark(0xFFFFFF, 179, 1);

    private static void check(boolean ok, String name) {
        if (!ok) throw new AssertionError(name);
    }

    private static void rejects(Class<? extends RuntimeException> type, Runnable action) {
        try {
            action.run();
        } catch (RuntimeException e) {
            if (type.isInstance(e)) return;
            throw e;
        }
        throw new AssertionError("Expected " + type.getSimpleName());
    }

    public static void main(String[] args) throws InterruptedException {
        check(LocatorMark.MAX_MARKS == 32, "limit");
        check(A.color() == 0 && A.bearing() == -180 && A.elevation() == -1, "lower");
        check(B.color() == 0xFFFFFF && B.bearing() == 179 && B.elevation() == 1, "upper");
        for (int yaw = -180; yaw <= 179; yaw++) {
            for (int dy = -1; dy <= 1; dy++) {
                LocatorMark m = new LocatorMark(0x812345, yaw, dy);
                check(m.bearing() == yaw && m.elevation() == dy && m.color() == 0x812345, "domain");
            }
        }
        for (int c : new int[]{-1, Integer.MIN_VALUE, 0x1000000, Integer.MAX_VALUE})
            rejects(IllegalArgumentException.class, () -> new LocatorMark(c, 0, 0));
        for (int y : new int[]{-181, 180, Integer.MIN_VALUE, Integer.MAX_VALUE})
            rejects(IllegalArgumentException.class, () -> new LocatorMark(0, y, 0));
        for (int e : new int[]{-2, 2, -128, 127})
            rejects(IllegalArgumentException.class, () -> new LocatorMark(0, 0, e));
        LocatorCache.clear();
        try {
            check(LocatorCache.current().isEmpty(), "initial");
            ArrayList<LocatorMark> src = new ArrayList<>(Collections.nCopies(32, A));
            src.set(31, B);
            LocatorCache.replace(src);
            src.clear();
            List<LocatorMark> saved = LocatorCache.current();
            check(saved.size() == 32 && saved.get(31).equals(B), "defensive copy");
            rejects(UnsupportedOperationException.class, () -> saved.set(0, B));
            rejects(IllegalArgumentException.class, () -> LocatorCache.replace(Collections.nCopies(33, A)));
            rejects(NullPointerException.class, () -> LocatorCache.replace(null));
            rejects(NullPointerException.class, () -> LocatorCache.replace(Arrays.asList(A, null)));
            check(LocatorCache.current().equals(saved), "failed replacement atomicity");
            LocatorCache.replace(List.of(B));
            check(LocatorCache.current().equals(List.of(B)), "replace not append");
            LocatorCache.replace(List.of());
            check(LocatorCache.current().isEmpty(), "empty invalidates immediately");
            LocatorCache.replace(List.of(A));
            LocatorCache.clear();
            LocatorCache.clear();
            check(LocatorCache.current().isEmpty(), "idempotent clear");
            LocatorCache.replace(List.of(A));
            Thread.sleep(1200);
            check(LocatorCache.current().equals(List.of(A)), "premature expiry");
            LocatorCache.replace(List.of(B));
            Thread.sleep(1000);
            check(LocatorCache.current().equals(List.of(B)), "renewal");
            Thread.sleep(1100);
            check(LocatorCache.current().isEmpty(), "monotonic expiry without ticks");
        } finally {
            LocatorCache.clear();
        }
    }
}
