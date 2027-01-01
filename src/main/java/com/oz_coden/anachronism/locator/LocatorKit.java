package com.oz_coden.anachronism.locator;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.PriorityQueue;
import java.util.Set;
import java.util.UUID;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.AbstractSkullBlock;
import net.minecraft.world.scores.Team;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;

/**
 * Server-authoritative player locator. Positions and identities remain on the server.
 * Each pass scans players within each dimension, retaining at most 32 candidates
 * per viewer. Time is O(sum(P_dimension^2) * log(32)) every ten server ticks;
 * auxiliary storage is O(P_dimension + 32), excluding the configured opt-out set.
 * No chunk queries, block ray casts or client-side visibility assumptions are used.
 */
public final class LocatorKit {
    private static final int UPDATE_INTERVAL = 10;
    private static final int MAX_MARKS = 32;
    private static final int BEARING_STEP = 5;
    private static final double ELEVATION_THRESHOLD = 6.0D;
    private static final int DEFAULT_COLOR = 0xFFFFFF;
    private static final String HIDDEN_TAG = "anachronism.locator.hidden";

    private static boolean enabled;
    private static Set<UUID> excluded = Set.of();

    private static GameRules.Key<GameRules.BooleanValue> locatorRule;

    private static final Comparator<Candidate> NEAREST_FIRST = Comparator
            .comparingDouble(Candidate::distanceSquared)
            .thenComparingInt(candidate -> candidate.player().getId());

    // Read the existing per-world file locally. Forge SERVER specs are sent to clients.
    private static void loadPrivacy(net.minecraftforge.event.server.ServerStartingEvent event) {
        enabled = false;
        excluded = Set.of();
        var file = event.getServer().getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT)
                .resolve("serverconfig/anachronism-locator-server.toml");
        try {
            if (java.nio.file.Files.notExists(file)) {
                java.nio.file.Files.createDirectories(file.getParent());
                java.nio.file.Files.writeString(file, "[locator]\nenabled = true\noptOutUuids = []\n",
                        java.nio.file.StandardOpenOption.CREATE_NEW);
            }
            try (var cfg = com.electronwill.nightconfig.core.file.FileConfig.of(file)) {
                cfg.load();
                Object values = cfg.get("locator.optOutUuids");
                if (!(values instanceof List<?> list)) throw new IllegalArgumentException();
                Set<UUID> hidden = new HashSet<>();
                for (Object entry : list) {
                    if (!isCanonicalUuid(entry)) throw new IllegalArgumentException();
                    hidden.add(UUID.fromString((String) entry));
                }
                excluded = Set.copyOf(hidden);
                enabled = Boolean.TRUE.equals(cfg.get("locator.enabled"));
            }
        } catch (RuntimeException | java.io.IOException invalid) {
            com.mojang.logging.LogUtils.getLogger().warn("Invalid locator configuration; locator disabled");
        }
    }

    private LocatorKit() {
    }

    /** Called once from the mod constructor with the mod event bus. */
    public static void register(IEventBus bus) {
        MinecraftForge.EVENT_BUS.addListener(LocatorKit::loadPrivacy);
        LocatorNetwork.register();
        bus.addListener(LocatorKit::commonSetup);
        MinecraftForge.EVENT_BUS.addListener(LocatorKit::serverTick);
    }

    private static void commonSetup(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            locatorRule = GameRules.register("anachronismLocator",
                    GameRules.Category.PLAYER, GameRules.BooleanValue.create(true));
        });
    }

    private static boolean isCanonicalUuid(Object value) {
        if (!(value instanceof String text) || text.length() != 36) {
            return false;
        }
        try {
            return UUID.fromString(text).toString().equalsIgnoreCase(text);
        } catch (IllegalArgumentException ignored) {
            return false;
        }
    }

    private static void serverTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }

        MinecraftServer server = event.getServer();
        if (server.getTickCount() % UPDATE_INTERVAL != 0) {
            return;
        }

        for (ServerLevel level : server.getAllLevels()) {
            List<ServerPlayer> viewers = level.players();
            if (viewers.isEmpty()) {
                continue;
            }

            if (!enabled || locatorRule == null || !level.getGameRules().getBoolean(locatorRule)) {
                for (ServerPlayer viewer : viewers) {
                    LocatorNetwork.send(viewer, List.of());
                }
                continue;
            }

            List<ServerPlayer> candidates = new ArrayList<>(viewers.size());
            for (ServerPlayer player : viewers) {
                if (isEligibleTarget(player, level, excluded)) {
                    candidates.add(player);
                }
            }

            for (ServerPlayer viewer : viewers) {
                if (viewer.isRemoved() || !viewer.isAlive() || viewer.isSpectator()
                        || viewer.serverLevel() != level) {
                    LocatorNetwork.send(viewer, List.of());
                    continue;
                }
                LocatorNetwork.send(viewer, snapshot(viewer, candidates));
            }
        }
    }

    private static boolean isEligibleTarget(ServerPlayer player, ServerLevel level,
                                            Set<UUID> excluded) {
        if (player.serverLevel() != level || player.isRemoved() || !player.isAlive()
                || player.isSpectator() || player.isInvisible()
                || player.isCrouching() || player.isShiftKeyDown()
                || excluded.contains(player.getUUID())) {
            return false;
        }

        // Explicit cooperation point for commands and server-side vanish systems.
        // Forge has no universal per-viewer vanish API.
        Set<String> tags = player.getTags();
        if (tags.contains(HIDDEN_TAG) || tags.contains("vanished")) {
            return false;
        }

        if (level.getServer().getPlayerList().getPlayer(player.getUUID()) != player) {
            return false;
        }

        ItemStack head = player.getItemBySlot(EquipmentSlot.HEAD);
        if (head.is(Items.CARVED_PUMPKIN) || head.is(Items.PUMPKIN)
                || head.is(Items.JACK_O_LANTERN)) {
            return false;
        }
        return !(head.getItem() instanceof BlockItem blockItem
                && blockItem.getBlock() instanceof AbstractSkullBlock);
    }

    private static boolean visibleTo(ServerPlayer viewer, ServerPlayer target) {
        if (viewer == target || target.isInvisibleTo(viewer)
                || !target.broadcastToPlayer(viewer)) {
            return false;
        }

        // Respect the target team's name-tag concealment policy even though the
        // locator itself never transmits names. Invisibility was rejected earlier,
        // including friendly invisibility visible to members of the same team.
        Team team = target.getTeam();
        if (team == null) {
            return true;
        }
        return switch (team.getNameTagVisibility()) {
            case ALWAYS -> true;
            case NEVER -> false;
            case HIDE_FOR_OTHER_TEAMS -> team.isAlliedTo(viewer.getTeam());
            case HIDE_FOR_OWN_TEAM -> !team.isAlliedTo(viewer.getTeam());
        };
    }

    private static List<LocatorMark> snapshot(ServerPlayer viewer,
                                               List<ServerPlayer> candidates) {
        // The farthest retained candidate is always at the heap head.
        PriorityQueue<Candidate> nearest = new PriorityQueue<>(MAX_MARKS,
                NEAREST_FIRST.reversed());

        for (ServerPlayer target : candidates) {
            if (!visibleTo(viewer, target)) {
                continue;
            }
            double distanceSquared = viewer.distanceToSqr(target);
            if (!Double.isFinite(distanceSquared)) {
                continue;
            }

            if (nearest.size() == MAX_MARKS) {
                Candidate farthest = nearest.peek();
                int comparison = Double.compare(distanceSquared, farthest.distanceSquared());
                if (comparison > 0 || (comparison == 0
                        && target.getId() >= farthest.player().getId())) {
                    continue;
                }
                nearest.poll();
            }
            nearest.add(new Candidate(target, distanceSquared));
        }

        if (nearest.isEmpty()) {
            return List.of();
        }

        List<LocatorMark> marks = new ArrayList<>(nearest.size());
        for (Candidate candidate : nearest) {
            marks.add(toMark(viewer, candidate.player()));
        }

        // Do not expose the heap's distance-dependent iteration order.
        marks.sort(Comparator.comparingInt(LocatorMark::bearing)
                .thenComparingInt(LocatorMark::elevation)
                .thenComparingInt(LocatorMark::color));
        return List.copyOf(marks);
    }

    private static LocatorMark toMark(ServerPlayer viewer, ServerPlayer target) {
        double dx = target.getX() - viewer.getX();
        double dz = target.getZ() - viewer.getZ();
        double dy = target.getY() - viewer.getY();

        // Absolute Minecraft yaw: south 0, west +90, north -180, east -90.
        // Quantize before transmission; never send the underlying vector.
        int bearing = 0;
        if (dx != 0.0D || dz != 0.0D) {
            double yaw = Math.toDegrees(Math.atan2(-dx, dz));
            int rounded = (int) Math.round(yaw / BEARING_STEP) * BEARING_STEP;
            bearing = Math.floorMod(rounded + 180, 360) - 180;
        }

        int elevation = dy >= ELEVATION_THRESHOLD ? 1
                : dy <= -ELEVATION_THRESHOLD ? -1 : 0;
        Team team = target.getTeam();
        Integer teamColor = team == null ? null : team.getColor().getColor();
        int color = teamColor == null ? DEFAULT_COLOR : teamColor & 0xFFFFFF;
        return new LocatorMark(color, bearing, elevation);
    }

    private record Candidate(ServerPlayer player, double distanceSquared) {
    }
}
