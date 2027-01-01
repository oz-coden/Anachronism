package com.oz_coden.anachronism.combat;

public final class MaceMathTest {
    private MaceMathTest() {
    }

    public static void main(String[] args) {
        testThreshold();
        testDamageTiers();
        testDensity();
        testInvalidDistances();
        testInvalidDensity();
    }

    private static void testThreshold() {
        check(0.0, 0, 0.0);
        check(-0.0, 5, 0.0);
        check(Double.MIN_VALUE, 5, 0.0);
        check(1.0, 3, 0.0);
        check(Math.nextDown(1.5), 5, 0.0);
        check(1.5, 0, 0.0);
        check(1.5, 5, 0.0);
        double above = Math.nextUp(1.5);
        check(above, 0, 4.0 * above);
        check(above, 5, 4.0 * above + 2.5 * above);
    }

    private static void testDamageTiers() {
        check(1.75, 0, 7.0);
        check(2.0, 0, 8.0);
        check(2.5, 0, 10.0);
        check(2.999, 0, 11.996);
        check(3.0, 0, 12.0);
        check(3.001, 0, 12.002);
        check(4.0, 0, 14.0);
        check(5.5, 0, 17.0);
        check(7.999, 0, 21.998);
        check(8.0, 0, 22.0);
        check(8.001, 0, 22.001);
        check(9.0, 0, 23.0);
        check(10.5, 0, 24.5);
        check(100.0, 0, 114.0);
        check(Double.MAX_VALUE, 0, Double.MAX_VALUE);
    }

    private static void testDensity() {
        check(2.0, 0, 8.0);
        check(2.0, 1, 9.0);
        check(2.0, 2, 10.0);
        check(2.0, 3, 11.0);
        check(2.0, 4, 12.0);
        check(2.0, 5, 13.0);
        check(2.5, 3, 13.75);
        check(3.0, 5, 19.5);
        check(5.5, 2, 22.5);
        check(8.0, 5, 42.0);
        check(10.0, 1, 29.0);
        check(10.0, 5, 49.0);
        check(100.0, 5, 364.0);
    }

    private static void testInvalidDistances() {
        expectInvalid(-Double.MIN_VALUE, 0);
        expectInvalid(-1.0, 3);
        expectInvalid(-Double.MAX_VALUE, 5);
        expectInvalid(Double.NaN, 0);
        expectInvalid(Double.POSITIVE_INFINITY, 5);
        expectInvalid(Double.NEGATIVE_INFINITY, 0);
    }

    private static void testInvalidDensity() {
        expectInvalid(0.0, -1);
        expectInvalid(0.0, 6);
        expectInvalid(1.5, -1);
        expectInvalid(1.5, 6);
        expectInvalid(3.0, -1);
        expectInvalid(8.0, 6);
        expectInvalid(10.0, Integer.MIN_VALUE);
        expectInvalid(10.0, Integer.MAX_VALUE);
    }

    private static void check(double distance, int density, double expected) {
        double actual = MaceMath.bonus(distance, density);
        if (actual == expected) {
            return;
        }
        double tolerance = expected == 0.0 ? 0.0 : 2.0 * Math.ulp(expected);
        if (!Double.isFinite(actual) || Math.abs(actual - expected) > tolerance) {
            throw new AssertionError("bonus(" + distance + ", " + density
                    + "): expected " + expected + ", got " + actual);
        }
    }

    private static void expectInvalid(double distance, int density) {
        try {
            MaceMath.bonus(distance, density);
        } catch (IllegalArgumentException expected) {
            return;
        }
        throw new AssertionError("Expected IllegalArgumentException for bonus("
                + distance + ", " + density + ")");
    }
}
