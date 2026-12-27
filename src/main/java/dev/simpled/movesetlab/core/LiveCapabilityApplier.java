package dev.simpled.movesetlab.core;

import dev.simpled.movesetlab.MovesetLab;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.Item;
import yesman.epicfight.api.data.reloader.ItemCapabilityReloadListener;
import yesman.epicfight.world.capabilities.EpicFightCapabilities;
import yesman.epicfight.world.capabilities.item.CapabilityItem;
import yesman.epicfight.world.capabilities.item.WeaponCapability;
import yesman.epicfight.world.capabilities.item.WeaponTypeReloadListener;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Núcleo independiente del lado lógico: construye una {@link CapabilityItem} a partir de los mismos
 * compounds que leería Epic Fight desde un datapack y la inyecta en el proveedor de capabilities.
 *
 * <p>El mapa de originales es estático y compartido: en un mundo de un jugador, el servidor integrado y el
 * cliente comparten el mismo {@code CommonItemCapabilityProvider}, así que guardar el original una sola vez
 * evita que el cliente "recuerde" como original una capability ya modificada.</p>
 */
public final class LiveCapabilityApplier {
    private LiveCapabilityApplier() {}

    private static final Map<Item, Optional<CapabilityItem>> ORIGINALS = new ConcurrentHashMap<>();
    private static final Map<Item, CapabilityItem> INJECTED = new ConcurrentHashMap<>();

    public static ResourceLocation liveTypeId(Item item) {
        ResourceLocation key = BuiltInRegistries.ITEM.getKey(item);
        return MovesetLab.id("live/" + key.getNamespace() + "/" + key.getPath());
    }

    /**
     * Construye la capability usando los deserializadores oficiales de Epic Fight.
     * Si {@code weaponType} está vacío e {@code itemCapability} trae {@code "type"}, aplica directamente
     * ese preset registrado en {@link WeaponTypeReloadListener} (Epic Fight, addons o datapacks).
     *
     * @throws RuntimeException con un mensaje legible si el JSON o preset no es válido
     */
    public static CapabilityItem build(Item item, CompoundTag weaponType, CompoundTag itemCapability) {
        if (weaponType.isEmpty() && itemCapability.contains("type")) {
            return ItemCapabilityReloadListener.deserializeWeapon(item, itemCapability.copy());
        }
        ResourceLocation typeId = liveTypeId(item);
        WeaponCapability.Builder builder = WeaponTypeReloadListener.deserializeWeaponCapabilityBuilder(typeId, weaponType.copy());
        // Se registra un builder nuevo justo antes de deserializar para que los atributos no se acumulen.
        WeaponTypeReloadListener.register(typeId, builder);
        CompoundTag cap = itemCapability.copy();
        cap.putString("type", typeId.toString());
        return ItemCapabilityReloadListener.deserializeWeapon(item, cap);
    }

    /** Sustituye la capability del item. Devuelve la nueva capability. */
    public static synchronized CapabilityItem apply(Item item, CompoundTag weaponType, CompoundTag itemCapability) {
        CapabilityItem built = build(item, weaponType, itemCapability);
        CapabilityItem current = EpicFightCapabilities.ITEM_CAPABILITY_PROVIDER.get(item);
        CapabilityItem injected = INJECTED.get(item);
        // Si no habíamos tocado el item, o si un /reload lo sustituyó desde entonces, lo actual es el "original".
        if (!ORIGINALS.containsKey(item) || (injected != null && current != injected)) {
            ORIGINALS.put(item, Optional.ofNullable(current));
        }
        EpicFightCapabilities.ITEM_CAPABILITY_PROVIDER.put(item, built);
        INJECTED.put(item, built);
        return built;
    }

    /** Restaura la capability original. Devuelve true si había algo que restaurar. */
    public static synchronized boolean restore(Item item) {
        Optional<CapabilityItem> original = ORIGINALS.remove(item);
        CapabilityItem injected = INJECTED.remove(item);
        if (original == null) return false;
        // Solo restauramos si la capability actual sigue siendo la nuestra.
        if (injected == null || EpicFightCapabilities.ITEM_CAPABILITY_PROVIDER.get(item) == injected) {
            EpicFightCapabilities.ITEM_CAPABILITY_PROVIDER.put(item, original.orElse(null));
        }
        return true;
    }

    public static boolean isLive(Item item) {
        return INJECTED.containsKey(item);
    }

    /** Olvida todo el estado (al salir del mundo / parar el servidor). */
    public static synchronized void clearState() {
        ORIGINALS.clear();
        INJECTED.clear();
    }
}
