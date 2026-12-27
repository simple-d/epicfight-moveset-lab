package dev.simpled.movesetlab.client;

import dev.simpled.movesetlab.MovesetLab;
import dev.simpled.movesetlab.core.LiveCapabilityApplier;
import dev.simpled.movesetlab.network.MovesetLabNetwork;
import dev.simpled.movesetlab.network.S2CResetMoveset;
import dev.simpled.movesetlab.network.S2CSyncMoveset;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import yesman.epicfight.client.world.capabilites.entitypatch.player.LocalPlayerPatch;
import yesman.epicfight.world.capabilities.EpicFightCapabilities;

public final class ClientPayloadHandler {
    private ClientPayloadHandler() {}

    public static void handleSync(S2CSyncMoveset payload, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            Item item = MovesetLabNetwork.resolveItem(payload.item());
            if (item == null) return;
            try {
                LiveCapabilityApplier.apply(item, payload.weaponType(), payload.itemCapability());
                refreshLocalPlayer();
            } catch (Exception e) {
                MovesetLab.LOGGER.warn("Error aplicando sync de moveset en cliente para {}: {}", payload.item(), e.getMessage());
            }
        });
    }

    public static void handleReset(S2CResetMoveset payload, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            Item item = MovesetLabNetwork.resolveItem(payload.item());
            if (item == null) return;
            LiveCapabilityApplier.restore(item);
            refreshLocalPlayer();
        });
    }

    private static void refreshLocalPlayer() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        LocalPlayerPatch patch = EpicFightCapabilities.getLocalPlayerPatch(mc.player);
        if (patch != null) {
            patch.updateHeldItem(
                patch.getHoldingItemCapability(InteractionHand.MAIN_HAND),
                patch.getHoldingItemCapability(InteractionHand.OFF_HAND)
            );
        }
    }
}
