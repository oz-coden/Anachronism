package com.oz_coden.anachronism.future;

import java.util.Objects;
import net.minecraft.world.level.block.WeatheringCopper;

public record Finish(WeatheringCopper.WeatherState age, boolean waxed) {
    public Finish {
        Objects.requireNonNull(age, "age");
    }

    public String id(String base) {
        Objects.requireNonNull(base, "base");
        String prefix = switch (age) {
            case UNAFFECTED -> "";
            case EXPOSED -> "exposed_";
            case WEATHERED -> "weathered_";
            case OXIDIZED -> "oxidized_";
        };
        return (waxed ? "waxed_" : "") + prefix + base;
    }
}
