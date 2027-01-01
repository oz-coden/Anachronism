package com.oz_coden.anachronism.combat;

/**
 * Standalone tests for SpearMath. No external test framework required.
 */
public final class SpearMathTest {
    private SpearMathTest() {
    }

    public static void main(String[] args) {
        testZero();
        testThreshold();
        testScaling();
        testSaturation();
        testFiniteBoundaries();
        testInvalidInputs();
    }

    private static void testZero() {
        check(0.0, SpearMath.bonus(0.0, 0.0, 0.0, 0.0), "all zero");
        check(0.0, SpearMath.bonus(0.0, 2.0, 3.0, 10.0), "zero speed");
        check(0.0, SpearMath.bonus(5.0, 2.0, 0.0, 10.0), "zero multiplier");
        check(0.0, SpearMath.bonus(5.0, 2.0, 3.0, 0.0), "zero cap");
        check(0.0, SpearMath.bonus(-0.0, -0.0, -0.0, -0.0), "signed zero");
    }

    private static void testThreshold() {
        check(0.0, SpearMath.bonus(1.0, 2.0, 3.0, 10.0), "below threshold");
        check(0.0, SpearMath.bonus(2.0, 2.0, 3.0, 10.0), "at threshold");
        check(0.0, SpearMath.bonus(Math.nextDown(2.0), 2.0, 1.0, 10.0), "immediately below threshold");
        check(Math.ulp(2.0), SpearMath.bonus(Math.nextUp(2.0), 2.0, 1.0, 10.0), "immediately above threshold");
    }

    private static void testScaling() {
        check(6.0, SpearMath.bonus(5.0, 2.0, 2.0, 10.0), "linear scaling");
        check(1.25, SpearMath.bonus(3.5, 1.0, 0.5, 10.0), "fractional scaling");
        check(8.0, SpearMath.bonus(4.0, 0.0, 2.0, 10.0), "zero threshold");
    }

    private static void testSaturation() {
        check(9.0, SpearMath.bonus(5.0, 2.0, 3.0, 10.0), "below cap");
        check(10.0, SpearMath.bonus(7.0, 2.0, 2.0, 10.0), "exactly at cap");
        check(10.0, SpearMath.bonus(8.0, 2.0, 2.0, 10.0), "above cap");
        check(10.0, SpearMath.bonus(1000.0, 2.0, 2.0, 10.0), "saturated bonus");
        check(10.0, SpearMath.bonus(Double.MAX_VALUE, 0.0, Double.MAX_VALUE, 10.0), "overflow saturates at cap");
    }

    private static void testFiniteBoundaries() {
        check(Double.MIN_VALUE, SpearMath.bonus(Double.MIN_VALUE, 0.0, 1.0, 1.0), "smallest positive speed");
        check(Double.MIN_VALUE, SpearMath.bonus(1.0, 0.0, 1.0, Double.MIN_VALUE), "smallest positive cap");
        check(Double.MAX_VALUE, SpearMath.bonus(Double.MAX_VALUE, 0.0, 1.0, Double.MAX_VALUE), "largest finite speed");
        check(0.0, SpearMath.bonus(Double.MAX_VALUE, Double.MAX_VALUE, Double.MAX_VALUE, Double.MAX_VALUE), "largest finite threshold");
        check(0.0, SpearMath.bonus(Double.MIN_VALUE, 0.0, Double.MIN_VALUE, 1.0), "multiplication underflow");
        check(0.0, SpearMath.bonus(Double.MAX_VALUE, 0.0, 0.0, Double.MAX_VALUE), "largest speed with zero multiplier");
    }

    private static void testInvalidInputs() {
        double[] invalid = {
            -1.0,
            -Double.MIN_VALUE,
            -Double.MAX_VALUE,
            Double.NaN,
            Double.POSITIVE_INFINITY,
            Double.NEGATIVE_INFINITY
        };

        for (double value : invalid) {
            expectInvalid(value, 1.0, 1.0, 1.0, "closingSpeed");
            expectInvalid(1.0, value, 1.0, 1.0, "threshold");
            expectInvalid(1.0, 1.0, value, 1.0, "multiplier");
            expectInvalid(1.0, 1.0, 1.0, value, "cap");
        }
    }

    private static void check(double expected, double actual, String description) {
        if (expected != actual) {
            throw new AssertionError(description + ": expected " + expected + ", got " + actual);
        }
    }

    private static void expectInvalid(double closingSpeed, double threshold, double multiplier, double cap, String parameter) {
        try {
            SpearMath.bonus(closingSpeed, threshold, multiplier, cap);
        } catch (IllegalArgumentException expected) {
            return;
        }
        throw new AssertionError("Expected IllegalArgumentException for invalid " + parameter);
    }
}
