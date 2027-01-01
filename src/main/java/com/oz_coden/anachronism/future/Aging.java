package com.oz_coden.anachronism.future;

import java.util.Optional;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.WeatheringCopper;
import net.minecraft.world.level.block.state.BlockState;

public interface Aging extends WeatheringCopper {
    @Override
    default WeatheringCopper.WeatherState getAge() {
        Finish finish = CopperSet.finish((Block) this);
        if (finish == null || finish.waxed()) {
            throw new IllegalStateException("Aging requires a registered unwaxed copper block");
        }
        return finish.age();
    }

    @Override
    default Optional<BlockState> getNext(BlockState state) {
        Block block = state.getBlock();
        if (block != this) {
            return Optional.empty();
        }

        Finish finish = CopperSet.finish(block);
        String base = CopperSet.base(block);
        if (finish == null || finish.waxed() || base == null) {
            return Optional.empty();
        }

        WeatheringCopper.WeatherState nextAge = switch (finish.age()) {
            case UNAFFECTED -> WeatheringCopper.WeatherState.EXPOSED;
            case EXPOSED -> WeatheringCopper.WeatherState.WEATHERED;
            case WEATHERED -> WeatheringCopper.WeatherState.OXIDIZED;
            case OXIDIZED -> null;
        };
        if (nextAge == null) {
            return Optional.empty();
        }

        Block next = CopperSet.get(base, new Finish(nextAge, false));
        return Optional.of(next.withPropertiesOf(state));
    }
}
