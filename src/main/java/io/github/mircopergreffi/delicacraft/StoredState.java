package io.github.mircopergreffi.delicacraft;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * What a broken Delica remembers while it is an item, besides its luggage.
 *
 * @param fuel half tanks left
 * @param distance blocks already driven on the half tank in use
 * @param chains which wheels wear a snow chain, one bit each
 * @param wear damage taken, in durability points
 */
public record StoredState(int fuel, double distance, int chains, int wear) {
	public static final Codec<StoredState> CODEC = RecordCodecBuilder.create(instance -> instance.group(
			Codec.INT.fieldOf("fuel").forGetter(StoredState::fuel),
			Codec.DOUBLE.fieldOf("distance").forGetter(StoredState::distance),
			Codec.INT.optionalFieldOf("chains", 0).forGetter(StoredState::chains),
			Codec.INT.optionalFieldOf("wear", 0).forGetter(StoredState::wear)
	).apply(instance, StoredState::new));

	public static final StreamCodec<RegistryFriendlyByteBuf, StoredState> STREAM_CODEC = StreamCodec.composite(
			ByteBufCodecs.VAR_INT, StoredState::fuel,
			ByteBufCodecs.DOUBLE, StoredState::distance,
			ByteBufCodecs.VAR_INT, StoredState::chains,
			ByteBufCodecs.VAR_INT, StoredState::wear,
			StoredState::new);
}
