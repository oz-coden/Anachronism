package com.oz_coden.anachronism.locator;

import java.util.List;
import java.util.Objects;
import java.util.function.Supplier;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

public final class LocatorNetwork {
    private static final String PROTOCOL = "1";
    private static final int SNAPSHOT_ID = 0;
    private static final int MARK_BYTES = 6;

    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation("anachronism", "locator"),
            () -> PROTOCOL,
            PROTOCOL::equals,
            PROTOCOL::equals);

    private static boolean registered;

    private LocatorNetwork() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }

        CHANNEL.messageBuilder(Snapshot.class, SNAPSHOT_ID, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Snapshot::encode)
                .decoder(Snapshot::decode)
                .consumerMainThread(Snapshot::handle)
                .add();

        registered = true;
    }

    public static void send(ServerPlayer viewer, List<LocatorMark> marks) {
        Objects.requireNonNull(viewer, "viewer");
        Snapshot snapshot = new Snapshot(marks);
        CHANNEL.send(PacketDistributor.PLAYER.with(() -> viewer), snapshot);
    }

    private record Snapshot(List<LocatorMark> marks) {
        private Snapshot {
            Objects.requireNonNull(marks, "marks");
            if (marks.size() > LocatorMark.MAX_MARKS) {
                throw new IllegalArgumentException("Too many locator marks");
            }
            marks = List.copyOf(marks);
            if (marks.size() > LocatorMark.MAX_MARKS) {
                throw new IllegalArgumentException("Too many locator marks");
            }
        }

        private void encode(FriendlyByteBuf buffer) {
            buffer.writeByte(marks.size());
            for (LocatorMark mark : marks) {
                buffer.writeMedium(mark.color());
                buffer.writeShort(mark.bearing());
                buffer.writeByte(mark.elevation());
            }
        }

        private static Snapshot decode(FriendlyByteBuf buffer) {
            if (!buffer.isReadable()) {
                throw new IllegalArgumentException("Missing locator mark count");
            }

            int count = buffer.readUnsignedByte();
            if (count > LocatorMark.MAX_MARKS) {
                throw new IllegalArgumentException("Invalid locator mark count");
            }
            if (buffer.readableBytes() != count * MARK_BYTES) {
                throw new IllegalArgumentException("Invalid locator snapshot length");
            }

            LocatorMark[] marks = new LocatorMark[count];
            for (int i = 0; i < count; i++) {
                int color = buffer.readUnsignedMedium();
                int bearing = buffer.readShort();
                int elevation = buffer.readByte();
                marks[i] = new LocatorMark(color, bearing, elevation);
            }
            return new Snapshot(List.of(marks));
        }

        private void handle(Supplier<NetworkEvent.Context> context) {
            LocatorCache.replace(marks);
        }
    }
}
