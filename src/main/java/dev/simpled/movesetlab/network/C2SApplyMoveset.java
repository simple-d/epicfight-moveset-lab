package dev.simpled.movesetlab.network;

import dev.simpled.movesetlab.MovesetLab;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** Cliente -> servidor: aplica un moveset (compounds en formato datapack de Epic Fight) a un item. */
public record C2SApplyMoveset(String item, CompoundTag weaponType, CompoundTag itemCapability) implements CustomPacketPayload {
    public static final Type<C2SApplyMoveset> TYPE = new Type<>(MovesetLab.id("apply"));
    public static final StreamCodec<RegistryFriendlyByteBuf, C2SApplyMoveset> STREAM_CODEC = StreamCodec.composite(
        ByteBufCodecs.STRING_UTF8, C2SApplyMoveset::item,
        ByteBufCodecs.COMPOUND_TAG, C2SApplyMoveset::weaponType,
        ByteBufCodecs.COMPOUND_TAG, C2SApplyMoveset::itemCapability,
        C2SApplyMoveset::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
