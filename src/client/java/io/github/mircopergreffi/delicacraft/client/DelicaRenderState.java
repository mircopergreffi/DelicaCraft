package io.github.mircopergreffi.delicacraft.client;

import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.resources.Identifier;

public class DelicaRenderState extends EntityRenderState {
	public float yRot;
	public float hurtTime;
	public int hurtDir;
	public float damage;
	public float chassisPitch;
	public float chassisRoll;
	public float bodyPitch;
	public float bodyRoll;
	public double offset;
	public double heave;
	public final float[] travel = new float[4];
	public final float[] spin = new float[4];
	public final boolean[] chains = new boolean[4];
	public float steering;
	public boolean headlights;
	public String plate = "";
	/** ARGB tint of the bodywork, or 0 for the original white. */
	public int paint;
	/** Set when the local player is driving in first person, to draw their arms. */
	public DriverArms driverArms;

	/** What is needed to draw the driver's own arms. */
	public record DriverArms(AvatarRenderer<?> renderer, Identifier skin, boolean leftSleeve, boolean rightSleeve) {
	}
}
