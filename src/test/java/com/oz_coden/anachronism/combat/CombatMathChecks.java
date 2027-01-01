package com.oz_coden.anachronism.combat;

/** Compare both curves to independent piecewise calculations on a fixed grid. */
public final class CombatMathChecks {
    public static void main(String[] args) {
        for (int level = 0; level <= 5; level++) {
            double previous = 0;
            for (int i = 0; i <= 4096; i++) {
                double d = i / 32.0;
                double expected = d <= 1.5 ? 0 : 4 * Math.min(3, d)
                        + 2 * Math.max(0, Math.min(d, 8) - 3)
                        + Math.max(0, d - 8) + level * d / 2;
                double actual = MaceMath.bonus(d, level);
                if (actual != expected || actual < previous) throw new AssertionError("mace " + d);
                previous = actual;
            }
        }
        for (int i = 0; i <= 4096; i++) {
            double speed = i / 128.0;
            double expected = speed <= 1 ? 0 : speed >= 5 ? 12 : 3 * (speed - 1);
            if (SpearMath.bonus(speed, 1, 3, 12) != expected) throw new AssertionError("spear " + speed);
        }
    }
}
