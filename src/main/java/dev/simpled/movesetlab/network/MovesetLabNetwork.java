package dev.simpled.movesetlab.network;

import dev.simpled.movesetlab.MovesetLab;
import dev.simpled.movesetlab.client.ClientPayloadHandler;
import dev.simpled.movesetlab.server.LiveMovesetManager;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

public final class MovesetLabNetwork {
    private MovesetLabNetwork() {}

    public static final String VERSION = "1";

    public static void register(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar(VERSION);
        registrar.playToServer(C2SApplyMoveset.TYPE, C2SApplyMoveset.STREAM_CODEC, MovesetLabNetwork::handleApply);
        registrar.playToServer(C2SResetMoveset.TYPE, C2SResetMoveset.STREAM_CODEC, MovesetLabNetwork::handleReset);
        registrar.playToClient(S2CSyncMoveset.TYPE, S2CSyncMoveset.STREAM_CODEC, (p, ctx) -> ClientPayloadHandler.handleSync(p, ctx));
        registrar.playToClient(S2CResetMoveset.TYPE, S2CResetMoveset.STREAM_CODEC, (p, ctx) -> ClientPayloadHandler.handleReset(p, ctx));
    }

    /** Solo operadores (nivel 2) o el dueño de la partida en un jugador. */
    public static boolean canEdit(ServerPlayer player) {
        return player.hasPermissions(2) || player.server.isSingleplayerOwner(player.getGameProfile());
    }

    private static void handleApply(C2SApplyMoveset payload, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            if (!(ctx.player() instanceof ServerPlayer player)) return;
            if (!canEdit(player)) {
                player.sendSystemMessage(Component.translatable("movesetlab.msg.no_permission").withStyle(ChatFormatting.RED));
                return;
            }
            Item item = resolveItem(payload.item());
            if (item == null) {
                player.sendSystemMessage(Component.translatable("movesetlab.msg.unknown_item", payload.item()).withStyle(ChatFormatting.RED));
                return;
            }
            try {
                LiveMovesetManager.apply(player.server, item, payload.weaponType(), payload.itemCapability());
                player.sendSystemMessage(Component.translatable("movesetlab.msg.applied", payload.item()).withStyle(ChatFormatting.GREEN));
            } catch (Exception e) {
                MovesetLab.LOGGER.warn("Error aplicando moveset a {}", payload.item(), e);
                player.sendSystemMessage(Component.translatable("movesetlab.msg.apply_error", String.valueOf(e.getMessage())).withStyle(ChatFormatting.RED));
            }
        });
    }

    private static void handleReset(C2SResetMoveset payload, IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            if (!(ctx.player() instanceof ServerPlayer player)) return;
            if (!canEdit(player)) {
                player.sendSystemMessage(Component.translatable("movesetlab.msg.no_permission").withStyle(ChatFormatting.RED));
                return;
            }
            if (payload.item().isEmpty()) {
                int n = LiveMovesetManager.resetAll(player.server);
                player.sendSystemMessage(Component.translatable("movesetlab.msg.reset_all", n).withStyle(ChatFormatting.YELLOW));
                return;
            }
            Item item = resolveItem(payload.item());
            if (item == null) {
                player.sendSystemMessage(Component.translatable("movesetlab.msg.unknown_item", payload.item()).withStyle(ChatFormatting.RED));
                return;
            }
            LiveMovesetManager.reset(player.server, item);
            player.sendSystemMessage(Component.translatable("movesetlab.msg.reset", payload.item()).withStyle(ChatFormatting.YELLOW));
        });
    }

    public static Item resolveItem(String id) {
        ResourceLocation rl = ResourceLocation.tryParse(id);
        if (rl == null || !BuiltInRegistries.ITEM.containsKey(rl)) return null;
        return BuiltInRegistries.ITEM.get(rl);
    }
}
