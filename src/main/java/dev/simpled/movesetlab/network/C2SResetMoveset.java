package dev.simpled.movesetlab.network;

import dev.simpled.movesetlab.MovesetLab;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Cliente -> servidor: restaura un item ("" = todos). */
public record C2SResetMoveset(String item) implements CustomPacketPayload {
    public static final Type<C2SResetMoveset> TYPE = new Type<>(MovesetLab.id("reset"));
    public static final StreamCodec<RegistryFriendlyByteBuf, C2SResetMoveset> STREAM_CODEC = StreamCodec.composite(
        ByteBufCodecs.STRING_UTF8, C2SResetMoveset::item,
        C2SResetMoveset::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
