package dev.simpled.movesetlab.network;

import dev.simpled.movesetlab.MovesetLab;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Servidor -> cliente: aplica el moveset en vivo en el cliente. */
public record S2CSyncMoveset(String item, CompoundTag weaponType, CompoundTag itemCapability) implements CustomPacketPayload {
    public static final Type<S2CSyncMoveset> TYPE = new Type<>(MovesetLab.id("sync"));
    public static final StreamCodec<RegistryFriendlyByteBuf, S2CSyncMoveset> STREAM_CODEC = StreamCodec.composite(
        ByteBufCodecs.STRING_UTF8, S2CSyncMoveset::item,
        ByteBufCodecs.COMPOUND_TAG, S2CSyncMoveset::weaponType,
        ByteBufCodecs.COMPOUND_TAG, S2CSyncMoveset::itemCapability,
        S2CSyncMoveset::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
