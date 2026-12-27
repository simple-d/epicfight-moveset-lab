package dev.simpled.movesetlab.client;

import com.mojang.blaze3d.platform.InputConstants;
import dev.simpled.movesetlab.MovesetLab;
import dev.simpled.movesetlab.client.gui.MovesetEditorScreen;
import dev.simpled.movesetlab.core.LiveCapabilityApplier;
import dev.simpled.movesetlab.data.MovesetDraft;
import dev.simpled.movesetlab.data.MovesetExtractor;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.Commands;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import org.lwjgl.glfw.GLFW;
import yesman.epicfight.world.capabilities.EpicFightCapabilities;

public final class ClientEvents {
    private ClientEvents() {}

    public static final KeyMapping OPEN_EDITOR_KEY = new KeyMapping(
        "key.movesetlab.open_editor",
        InputConstants.Type.KEYSYM,
        GLFW.GLFW_KEY_M,
        "key.categories.movesetlab"
    );

    public static final KeyMapping QUICK_SWAP_KEY = new KeyMapping(
        "key.movesetlab.quick_swap",
        InputConstants.Type.KEYSYM,
        GLFW.GLFW_KEY_N,
        "key.categories.movesetlab"
    );

    /** Conserva el último borrador editado durante la sesión para iterar rápido al cerrar y volver a abrir. */
    private static MovesetDraft sessionDraft = null;

    public static MovesetDraft getOrInitSessionDraft(boolean forceFromHeld) {
        Minecraft mc = Minecraft.getInstance();
        if (forceFromHeld || sessionDraft == null) {
            if (mc.player != null) {
                ItemStack held = mc.player.getMainHandItem();
                if (!held.isEmpty()) {
                    sessionDraft = MovesetExtractor.fromItemStack(held, EpicFightCapabilities.getLocalPlayerPatch(mc.player));
                    return sessionDraft;
                }
            }
            if (sessionDraft == null) sessionDraft = MovesetDraft.createDefault();
        }
        return sessionDraft;
    }

    public static void setSessionDraft(MovesetDraft draft) {
        sessionDraft = draft;
    }

    public static void openEditor(boolean forceFromHeld) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        MovesetDraft draft = getOrInitSessionDraft(forceFromHeld);
        mc.setScreen(new MovesetEditorScreen(draft));
    }

    public static void openQuickSwap() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        mc.setScreen(new dev.simpled.movesetlab.client.gui.QuickSwapScreen());
    }

    @EventBusSubscriber(modid = MovesetLab.MODID, value = Dist.CLIENT)
    public static final class ClientModAndGameBus {
        @SubscribeEvent
        public static void onRegisterKeys(RegisterKeyMappingsEvent event) {
            event.register(OPEN_EDITOR_KEY);
            event.register(QUICK_SWAP_KEY);
        }

        @SubscribeEvent
        public static void onClientTick(ClientTickEvent.Post event) {
            while (OPEN_EDITOR_KEY.consumeClick()) {
                openEditor(false);
            }
            while (QUICK_SWAP_KEY.consumeClick()) {
                openQuickSwap();
            }
        }

        @SubscribeEvent
        public static void onRegisterClientCommands(RegisterClientCommandsEvent event) {
            event.getDispatcher().register(Commands.literal("mlab")
                .executes(ctx -> {
                    Minecraft.getInstance().execute(() -> openEditor(false));
                    return 1;
                })
                .then(Commands.literal("hand")
                    .executes(ctx -> {
                        Minecraft.getInstance().execute(() -> openEditor(true));
                        return 1;
                    }))
                .then(Commands.literal("swap")
                    .executes(ctx -> {
                        Minecraft.getInstance().execute(ClientEvents::openQuickSwap);
                        return 1;
                    }))
            );
        }

        @SubscribeEvent
        public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
            LiveCapabilityApplier.clearState();
            sessionDraft = null;
        }
    }
}
