package dev.simpled.movesetlab.network;

import dev.simpled.movesetlab.MovesetLab;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Servidor -> cliente: restaura la capability original de un item. */
public record S2CResetMoveset(String item) implements CustomPacketPayload {
    public static final Type<S2CResetMoveset> TYPE = new Type<>(MovesetLab.id("reset_client"));
    public static final StreamCodec<RegistryFriendlyByteBuf, S2CResetMoveset> STREAM_CODEC = StreamCodec.composite(
        ByteBufCodecs.STRING_UTF8, S2CResetMoveset::item,
        S2CResetMoveset::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
