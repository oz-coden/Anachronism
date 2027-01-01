package com.oz_coden.anachronism.combat;

public final class MaceMath {
    private MaceMath() {
    }

    public static double bonus(double distance, int density) {
        if (!Double.isFinite(distance) || distance < 0.0) {
            throw new IllegalArgumentException("Distance must be finite and nonnegative");
        }
        if (density < 0 || density > 5) {
            throw new IllegalArgumentException("Density must be between 0 and 5");
        }
        if (distance <= 1.5) {
            return 0.0;
        }

        double damage;
        if (distance <= 3.0) {
            damage = 4.0 * distance;
        } else if (distance <= 8.0) {
            damage = 12.0 + 2.0 * (distance - 3.0);
        } else {
            damage = 22.0 + (distance - 8.0);
        }

        return damage + 0.5 * density * distance;
    }
}
