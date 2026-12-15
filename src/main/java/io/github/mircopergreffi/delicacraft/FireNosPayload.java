package io.github.mircopergreffi.delicacraft;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** The driver pressing the NOS key. */
public record FireNosPayload() implements CustomPacketPayload {
	public static final Type<FireNosPayload> TYPE = new Type<>(DelicaCraft.id("fire_nos"));
	public static final StreamCodec<RegistryFriendlyByteBuf, FireNosPayload> CODEC = StreamCodec.unit(new FireNosPayload());

	@Override
	public Type<FireNosPayload> type() {
		return TYPE;
	}
}
