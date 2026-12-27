package dev.simpled.movesetlab.server;

import dev.simpled.movesetlab.MovesetLab;
import dev.simpled.movesetlab.core.LiveCapabilityApplier;
import dev.simpled.movesetlab.network.S2CResetMoveset;
import dev.simpled.movesetlab.network.S2CSyncMoveset;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.neoforge.network.PacketDistributor;
import yesman.epicfight.world.capabilities.EpicFightCapabilities;
import yesman.epicfight.world.capabilities.entitypatch.player.ServerPlayerPatch;
import yesman.epicfight.world.capabilities.item.CapabilityItem;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Estado autoritativo (servidor) de los movesets aplicados en vivo. Se guarda en
 * {@code <mundo>/data/movesetlab_live.dat} para sobrevivir a reinicios y se re-aplica tras /reload.
 */
public final class LiveMovesetManager {
    private LiveMovesetManager() {}

    public record Entry(CompoundTag weaponType, CompoundTag itemCapability) {}

    private static final Map<Item, Entry> ACTIVE = new LinkedHashMap<>();

    public static Map<Item, Entry> active() {
        return ACTIVE;
    }

    /** Aplica en el servidor, refresca jugadores y sincroniza a todos los clientes. */
    public static void apply(MinecraftServer server, Item item, CompoundTag weaponType, CompoundTag itemCapability) {
        List<Held> held = collectHolders(server, item);
        LiveCapabilityApplier.apply(item, weaponType, itemCapability);
        ACTIVE.put(item, new Entry(weaponType.copy(), itemCapability.copy()));
        refreshHolders(held);
        PacketDistributor.sendToAllPlayers(new S2CSyncMoveset(key(item), weaponType, itemCapability));
        save(server);
    }

    public static boolean reset(MinecraftServer server, Item item) {
        boolean had = ACTIVE.remove(item) != null;
        List<Held> held = collectHolders(server, item);
        boolean restored = LiveCapabilityApplier.restore(item);
        refreshHolders(held);
        PacketDistributor.sendToAllPlayers(new S2CResetMoveset(key(item)));
        save(server);
        return had || restored;
    }

    public static int resetAll(MinecraftServer server) {
        List<Item> items = new ArrayList<>(ACTIVE.keySet());
        items.forEach(i -> reset(server, i));
        return items.size();
    }

    /** Tras /reload, Epic Fight reconstruye todo: volvemos a inyectar nuestras capabilities. */
    public static void reapplyAll(MinecraftServer server) {
        ACTIVE.forEach((item, e) -> {
            try {
                List<Held> held = collectHolders(server, item);
                LiveCapabilityApplier.apply(item, e.weaponType(), e.itemCapability());
                refreshHolders(held);
            } catch (Exception ex) {
                MovesetLab.LOGGER.warn("No se pudo re-aplicar el moveset de {}: {}", key(item), ex.getMessage());
            }
        });
    }

    public static void syncTo(ServerPlayer player) {
        ACTIVE.forEach((item, e) -> PacketDistributor.sendToPlayer(player, new S2CSyncMoveset(key(item), e.weaponType(), e.itemCapability())));
    }

    // ------------------------------------------------------------------ refresco de jugadores

    private record Held(ServerPlayer player, InteractionHand hand, ItemStack stack, CapabilityItem oldCap) {}

    private static List<Held> collectHolders(MinecraftServer server, Item item) {
        List<Held> list = new ArrayList<>();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            for (InteractionHand hand : InteractionHand.values()) {
                ItemStack stack = p.getItemInHand(hand);
                if (stack.is(item)) list.add(new Held(p, hand, stack, EpicFightCapabilities.getItemStackCapability(stack)));
            }
        }
        return list;
    }

    /** Reproduce lo que hace Epic Fight al cambiar de item en la mano (atributos, innate skill, living motions). */
    private static void refreshHolders(List<Held> held) {
        for (Held h : held) {
            ServerPlayerPatch patch = EpicFightCapabilities.getServerPlayerPatch(h.player());
            if (patch == null) continue;
            CapabilityItem newCap = EpicFightCapabilities.getItemStackCapability(h.stack());
            try {
                if (h.hand() == InteractionHand.MAIN_HAND) {
                    if (!h.oldCap().isEmpty()) {
                        h.player().getAttributes().removeAttributeModifiers(h.oldCap().getAttributeModifiers(patch));
                        h.player().getAttributes().removeAttributeModifiers(h.oldCap().getAllAttributeModifiers());
                    }
                    if (!newCap.isEmpty()) {
                        h.player().getAttributes().addTransientAttributeModifiers(newCap.getAttributeModifiers(patch));
                    }
                }
                patch.updateHeldItem(h.oldCap(), newCap, h.stack(), h.stack(), h.hand());
                patch.modifyLivingMotionByCurrentItem(false);
            } catch (Exception ex) {
                MovesetLab.LOGGER.warn("Error refrescando el arma de {}: {}", h.player().getName().getString(), ex.getMessage());
            }
        }
    }

    // ------------------------------------------------------------------ persistencia

    private static Path file(MinecraftServer server) {
        return server.getWorldPath(LevelResource.ROOT).resolve("data").resolve("movesetlab_live.dat");
    }

    public static void save(MinecraftServer server) {
        CompoundTag root = new CompoundTag();
        ACTIVE.forEach((item, e) -> {
            CompoundTag t = new CompoundTag();
            t.put("weapon_type", e.weaponType());
            t.put("item_capability", e.itemCapability());
            root.put(key(item), t);
        });
        try {
            Path f = file(server);
            Files.createDirectories(f.getParent());
            NbtIo.writeCompressed(root, f);
        } catch (Exception ex) {
            MovesetLab.LOGGER.warn("No se pudo guardar {}: {}", file(server), ex.getMessage());
        }
    }

    public static void load(MinecraftServer server) {
        ACTIVE.clear();
        Path f = file(server);
        if (!Files.exists(f)) return;
        try {
            CompoundTag root = NbtIo.readCompressed(f, NbtAccounter.unlimitedHeap());
            for (String k : root.getAllKeys()) {
                ResourceLocation rl = ResourceLocation.tryParse(k);
                if (rl == null || !BuiltInRegistries.ITEM.containsKey(rl)) continue;
                CompoundTag t = root.getCompound(k);
                ACTIVE.put(BuiltInRegistries.ITEM.get(rl), new Entry(t.getCompound("weapon_type"), t.getCompound("item_capability")));
            }
        } catch (Exception ex) {
            MovesetLab.LOGGER.warn("No se pudo leer {}: {}", f, ex.getMessage());
        }
    }

    public static void clear() {
        ACTIVE.clear();
        LiveCapabilityApplier.clearState();
    }

    public static String key(Item item) {
        return BuiltInRegistries.ITEM.getKey(item).toString();
    }
}
