package com.oz_coden.anachronism.combat;

/**
 * Pure mathematical helpers for prototype spear combat.
 * This tunable model is not a verified vanilla formula.
 */
public final class SpearMath {
    private SpearMath() {
    }

    /**
     * Calculates a capped bonus from closing speed above a threshold.
     * This tunable model is not a verified vanilla formula.
     *
     * @param closingSpeed nonnegative finite closing speed
     * @param threshold nonnegative finite speed threshold
     * @param multiplier nonnegative finite bonus multiplier
     * @param cap nonnegative finite maximum bonus
     * @return min(cap, max(0, closingSpeed - threshold) * multiplier)
     * @throws IllegalArgumentException if any input is negative or non-finite
     */
    public static double bonus(double closingSpeed, double threshold, double multiplier, double cap) {
        validate(closingSpeed, "closingSpeed");
        validate(threshold, "threshold");
        validate(multiplier, "multiplier");
        validate(cap, "cap");

        return Math.min(cap, Math.max(0.0, closingSpeed - threshold) * multiplier);
    }

    private static void validate(double value, String name) {
        if (!Double.isFinite(value) || value < 0.0) {
            throw new IllegalArgumentException(name + " must be nonnegative and finite");
        }
    }
}
