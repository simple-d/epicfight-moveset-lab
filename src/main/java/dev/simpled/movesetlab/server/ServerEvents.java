package dev.simpled.movesetlab.server;

import dev.simpled.movesetlab.MovesetLab;
import net.minecraft.server.MinecraftServer;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.OnDatapackSyncEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;

public final class ServerEvents {
    private ServerEvents() {}

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        MinecraftServer server = event.getServer();
        LiveMovesetManager.load(server);
        if (!LiveMovesetManager.active().isEmpty()) {
            MovesetLab.LOGGER.info("Re-aplicando {} moveset(s) en vivo guardados en el mundo", LiveMovesetManager.active().size());
            LiveMovesetManager.reapplyAll(server);
        }
    }

    @SubscribeEvent
    public static void onServerStopping(ServerStoppingEvent event) {
        LiveMovesetManager.clear();
    }

    /**
     * Prioridad LOW para correr DESPUÉS de que Epic Fight termine su propia sincronización de datapacks.
     */
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onDatapackSync(OnDatapackSyncEvent event) {
        if (event.getPlayer() != null) {
            // Un jugador acaba de entrar (o /reload por jugador)
            LiveMovesetManager.syncTo(event.getPlayer());
        } else {
            // /reload global: Epic Fight acaba de reconstruir las capabilities; re-inyectamos las nuestras
            MinecraftServer server = event.getPlayerList().getServer();
            LiveMovesetManager.reapplyAll(server);
            event.getPlayerList().getPlayers().forEach(LiveMovesetManager::syncTo);
        }
    }

    @SubscribeEvent
    public static void onRegisterCommands(RegisterCommandsEvent event) {
        MovesetLabCommands.register(event.getDispatcher());
    }
}
