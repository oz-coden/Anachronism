package com.oz_coden.anachronism.bundle;

import java.util.Collections;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.Supplier;

import net.minecraft.network.Connection;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;

public final class BundleNetwork {
    private static final String PROTOCOL = "2";
    private static final Map<ServerPlayer, Permit> PERMITS = new WeakHashMap<>();
    private static final int CYCLE_MESSAGE = 0;
    private static final int COOLDOWN_TICKS = 2;

    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation("anachronism", "bundle"),
            () -> PROTOCOL,
            PROTOCOL::equals,
            PROTOCOL::equals);

    // Accessed by network threads and the server thread.
    private static final Set<Connection> IN_FLIGHT = Collections.synchronizedSet(
            Collections.newSetFromMap(new WeakHashMap<Connection, Boolean>()));

    // Accessed exclusively on the server thread.
    private static final Map<ServerPlayer, Integer> LAST_REQUEST = new WeakHashMap<>();

    private static boolean registered;

    private BundleNetwork() {
    }

    public static synchronized void register() {
        if (registered) {
            return;
        }

        CHANNEL.registerMessage(
                CYCLE_MESSAGE,
                CycleRequest.class,
                CycleRequest::encode,
                CycleRequest::decode,
                BundleNetwork::receive,
                Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(1, Intent.class, Intent::encode, Intent::decode,
                BundleNetwork::receiveIntent, Optional.of(NetworkDirection.PLAY_TO_SERVER));
        registered = true;
    }

    public static void send(int containerId, int stateId, int slot, int delta) {
        CycleRequest request = new CycleRequest(containerId, stateId, slot, delta);
        if (request.isWellFormed()) {
            CHANNEL.sendToServer(request);
        }
    }

    private static void receive(CycleRequest request, Supplier<NetworkEvent.Context> contextSupplier) {
        NetworkEvent.Context context = contextSupplier.get();
        context.setPacketHandled(true);

        if (context.getDirection() != NetworkDirection.PLAY_TO_SERVER
                || !request.isWellFormed()) {
            return;
        }

        Connection connection = context.getNetworkManager();
        if (!connection.isConnected() || !IN_FLIGHT.add(connection)) {
            return;
        }

        context.enqueueWork(() -> {
            try {
                ServerPlayer sender = context.getSender();
                if (sender != null && connection.isConnected()) {
                    handleOnServer(sender, request);
                }
            } finally {
                IN_FLIGHT.remove(connection);
            }
        });
    }

    private static void handleOnServer(ServerPlayer player, CycleRequest request) {
        MinecraftServer server = player.getServer();
        if (server == null || server.getPlayerList().getPlayer(player.getUUID()) != player
                || player.isRemoved() || !player.isAlive() || player.isSpectator()
                || player.isSleeping()) {
            return;
        }

        AbstractContainerMenu menu = player.containerMenu;
        if (menu.containerId != request.containerId()
                || menu.getStateId() != request.stateId()
                || request.slot() >= menu.slots.size()
                || !menu.getCarried().isEmpty()) {
            return;
        }

        int now = server.getTickCount();
        Integer previous = LAST_REQUEST.get(player);
        if (previous != null && Integer.compareUnsigned(now - previous, COOLDOWN_TICKS) < 0) {
            return;
        }
        LAST_REQUEST.put(player, now);

        if (!menu.stillValid(player)) {
            return;
        }

        // Flush pending server-side changes before trusting the supplied revision.
        menu.broadcastChanges();
        if (player.containerMenu != menu || menu.getStateId() != request.stateId()
                || !canScroll(player, menu, request.slot())) {
            return;
        }

        Slot slot = menu.getSlot(request.slot());
        ItemStack original = slot.getItem();
        ItemStack updated = original.copy();
        if (!BundleStore.cycle(updated, request.delta())) {
            return;
        }

        // Commit only the server-derived change to the same owned inventory slot.
        if (player.containerMenu != menu || menu.getStateId() != request.stateId()
                || slot.getItem() != original || !menu.getCarried().isEmpty()
                || updated.getCount() != 1 || updated.getItem() != original.getItem()
                || !slot.mayPlace(updated)) {
            return;
        }

        slot.set(updated);
        menu.broadcastChanges();
    }

    static boolean canScroll(Player player, AbstractContainerMenu menu, int slotIndex) {
        if (player.containerMenu != menu || player.isRemoved() || !player.isAlive()
                || player.isSpectator() || player.isSleeping()
                || !menu.getCarried().isEmpty()
                || slotIndex < 0 || slotIndex >= menu.slots.size()) {
            return false;
        }

        Slot slot = menu.getSlot(slotIndex);
        Inventory inventory = player.getInventory();
        if (slot.index != slotIndex || slot.container != inventory || !slot.isActive()) {
            return false;
        }

        int inventoryIndex = slot.getContainerSlot();
        if (inventoryIndex < 0 || inventoryIndex >= inventory.getContainerSize()
                || (inventoryIndex >= Inventory.INVENTORY_SIZE
                    && inventoryIndex != Inventory.SLOT_OFFHAND)) {
            return false;
        }

        ItemStack stack = slot.getItem();
        return stack == inventory.getItem(inventoryIndex)
                && !stack.isEmpty()
                && stack.getCount() == 1
                && BundleKit.isBundle(stack) && BundleStore.contents(stack).size() > 1
                && slot.mayPickup(player)
                && slot.mayPlace(stack);
    }

    private record Intent(int menu, int state, int slot, boolean cursor, int item,
                          int selected, int tagHash) {
        static Intent of(AbstractContainerMenu menu, Slot slot, boolean cursor, ItemStack bag) {
            return new Intent(menu.containerId, menu.getStateId(), slot.index, cursor,
                    net.minecraft.world.item.Item.getId(bag.getItem()), BundleStore.selected(bag),
                    java.util.Objects.hashCode(bag.getTag()));
        }

        static void encode(Intent value, FriendlyByteBuf out) {
            out.writeInt(value.menu).writeInt(value.state).writeInt(value.slot)
                    .writeBoolean(value.cursor).writeInt(value.item)
                    .writeInt(value.selected).writeInt(value.tagHash);
        }

        static Intent decode(FriendlyByteBuf in) {
            if (in.readableBytes() != 25) {
                in.skipBytes(in.readableBytes());
                return new Intent(-1, -1, -1, false, -1, -1, 0);
            }
            return new Intent(in.readInt(), in.readInt(), in.readInt(), in.readBoolean(),
                    in.readInt(), in.readInt(), in.readInt());
        }
    }

    private record Permit(AbstractContainerMenu menu, Intent intent, int tick) {
    }

    private static void receiveIntent(Intent intent, Supplier<NetworkEvent.Context> supplier) {
        NetworkEvent.Context context = supplier.get();
        context.setPacketHandled(true);
        if (context.getDirection() != NetworkDirection.PLAY_TO_SERVER
                || intent.menu < 0 || intent.state < 0 || intent.state > 0x7FFF
                || intent.slot < 0 || intent.selected < 0 || intent.selected >= 64) {
            return;
        }
        context.enqueueWork(() -> {
            ServerPlayer player = context.getSender();
            if (player == null) {
                return;
            }
            PERMITS.remove(player);
            AbstractContainerMenu menu = player.containerMenu;
            if (menu.containerId == intent.menu && menu.getStateId() == intent.state
                    && intent.slot < menu.slots.size() && player.isAlive()
                    && !player.isSpectator() && !player.isRemoved() && !player.isSleeping()
                    && menu.stillValid(player)) {
                PERMITS.put(player, new Permit(menu, intent, player.tickCount));
            }
        });
    }

    // The client item hook runs before vanilla sends its container-click packet.
    // Never perform an inventory mutation in the intent handler.
    static boolean authorizeExtraction(Player player, Slot slot, ItemStack bag, boolean cursor) {
        AbstractContainerMenu menu = player.containerMenu;
        if (player.level().isClientSide && player.isCreative()
                && (slot.index < 0 || slot.index >= menu.slots.size()
                    || menu.getSlot(slot.index) != slot)) {
            // Creative inventory delegates clicks to the underlying inventory menu.
            return true;
        }
        Permit permit = player instanceof ServerPlayer serverPlayer
                ? PERMITS.remove(serverPlayer) : null;
        if (slot.index < 0 || slot.index >= menu.slots.size()
                || menu.getSlot(slot.index) != slot || !slot.isActive()
                || (cursor ? menu.getCarried() != bag || !slot.getItem().isEmpty()
                           : slot.getItem() != bag || !menu.getCarried().isEmpty())) {
            return false;
        }
        Intent intent = Intent.of(menu, slot, cursor, bag);
        if (player.level().isClientSide) {
            CHANNEL.sendToServer(intent);
            return true;
        }
        return permit != null && permit.menu == menu && permit.intent.equals(intent)
                && Integer.compareUnsigned(player.tickCount - permit.tick, 2) <= 0
                && player.isAlive() && !player.isRemoved() && !player.isSpectator()
                && !player.isSleeping() && menu.stillValid(player);
    }

    private record CycleRequest(int containerId, int stateId, int slot, int delta) {
        private static final int ENCODED_SIZE = Integer.BYTES * 3 + Byte.BYTES;

        private boolean isWellFormed() {
            return containerId >= 0 && stateId >= 0 && stateId <= 0x7FFF
                    && slot >= 0 && (delta == -1 || delta == 1);
        }

        private static void encode(CycleRequest request, FriendlyByteBuf buffer) {
            buffer.writeInt(request.containerId());
            buffer.writeInt(request.stateId());
            buffer.writeInt(request.slot());
            buffer.writeByte(request.delta());
        }

        private static CycleRequest decode(FriendlyByteBuf buffer) {
            if (buffer.readableBytes() != ENCODED_SIZE) {
                buffer.skipBytes(buffer.readableBytes());
                return new CycleRequest(-1, -1, -1, 0);
            }
            return new CycleRequest(buffer.readInt(), buffer.readInt(),
                    buffer.readInt(), buffer.readByte());
        }
    }
}
