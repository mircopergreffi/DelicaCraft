package io.github.mircopergreffi.delicacraft.client;

import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;

/** The lean of the Delica someone is sitting in, carried on their render state. */
public record RiderTilt(float yRot, float pitch, float roll) {
	public static final RenderStateDataKey<RiderTilt> KEY = RenderStateDataKey.create(() -> "delicacraft:rider_tilt");
}
