package io.github.mircopergreffi.delicacraft;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/** The driver pressing the headlights key. */
public record HeadlightsPayload() implements CustomPacketPayload {
	public static final Type<HeadlightsPayload> TYPE = new Type<>(DelicaCraft.id("headlights"));
	public static final StreamCodec<RegistryFriendlyByteBuf, HeadlightsPayload> CODEC = StreamCodec.unit(new HeadlightsPayload());

	@Override
	public Type<HeadlightsPayload> type() {
		return TYPE;
	}
}
