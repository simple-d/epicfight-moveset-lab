package dev.simpled.movesetlab;

import com.mojang.logging.LogUtils;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import org.slf4j.Logger;
import dev.simpled.movesetlab.network.MovesetLabNetwork;
import dev.simpled.movesetlab.server.ServerEvents;

@Mod(MovesetLab.MODID)
public final class MovesetLab {
    public static final String MODID = "movesetlab";
    public static final Logger LOGGER = LogUtils.getLogger();

    public MovesetLab(IEventBus modBus) {
        modBus.addListener(MovesetLabNetwork::register);
        NeoForge.EVENT_BUS.register(ServerEvents.class);
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MODID, path);
    }
}
