package io.github.mircopergreffi.delicacraft.client;

import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;

/** What the Delica someone is sitting in does to their pose, carried on their render state. */
public record RiderTilt(float yRot, float pitch, float roll, boolean driving, float steering) {
	public static final RenderStateDataKey<RiderTilt> KEY = RenderStateDataKey.create(() -> "delicacraft:rider_tilt");
}
