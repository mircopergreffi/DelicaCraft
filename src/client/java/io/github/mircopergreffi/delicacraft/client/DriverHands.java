package io.github.mircopergreffi.delicacraft.client;

import net.minecraft.util.Mth;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Where the driver's arms have to point to hold the steering wheel.
 *
 * <p>Vehicle coordinates are in model pixels: x left, y up, z forward. Player model coordinates,
 * as used by the arm parts, have x to the player's left, y down and z backwards.
 */
public final class DriverHands {
	/** How far the steering wheel turns each way, in radians. */
	public static final float MAX_WHEEL_TURN = 50.0F * Mth.DEG_TO_RAD;

	// The hub and tilt of the wheel, as in tools/generate_model.py.
	private static final Vector3f HUB = new Vector3f(-8.0F, 24.0F, 19.5F);
	private static final float TILT = 25.0F * Mth.DEG_TO_RAD;
	private static final float GRIP_RADIUS = 4.5F;
	/** Where the hands are with the wheel straight, measured from the top. */
	private static final float GRIP_ANGLE = 65.0F * Mth.DEG_TO_RAD;

	/** Scale the player model is drawn at, and the height of its origin above the feet. */
	public static final float PLAYER_SCALE = 0.9375F;
	private static final float ORIGIN_HEIGHT = 24.016F;
	/** The driver's feet: the front right seat, less the height players sit above their position. */
	private static final Vector3f FEET = new Vector3f(-8.0F, (0.97F - 0.6F) * 16.0F, 0.70F * 16.0F);

	private DriverHands() {
	}

	/** Shoulder joint of an arm, in player model coordinates. */
	public static Vector3f shoulder(boolean left) {
		return new Vector3f(left ? 5.0F : -5.0F, 2.0F, 0.0F);
	}

	/** Shoulder joint of an arm, in vehicle coordinates. */
	public static Vector3f shoulderInVehicle(boolean left) {
		Vector3f shoulder = shoulder(left);
		return new Vector3f(
				FEET.x + shoulder.x * PLAYER_SCALE,
				FEET.y + (ORIGIN_HEIGHT - shoulder.y) * PLAYER_SCALE,
				FEET.z - shoulder.z * PLAYER_SCALE);
	}

	/**
	 * The rotation that brings a hand onto the wheel.
	 *
	 * @param steering from -1 (full left) to 1 (full right)
	 * @param roll rotation the arm part already has around its own z axis
	 */
	public static Quaternionf armRotation(boolean left, float steering, float roll) {
		float angle = (left ? -GRIP_ANGLE : GRIP_ANGLE) + steering * MAX_WHEEL_TURN;
		float across = GRIP_RADIUS * Mth.sin(angle); // towards the driver's right
		float up = GRIP_RADIUS * Mth.cos(angle);
		Vector3f hand = new Vector3f(HUB.x - across, HUB.y + up * Mth.cos(TILT), HUB.z + up * Mth.sin(TILT) - 0.5F);

		Vector3f reach = new Vector3f(
				(hand.x - FEET.x) / PLAYER_SCALE,
				ORIGIN_HEIGHT - (hand.y - FEET.y) / PLAYER_SCALE,
				-(hand.z - FEET.z) / PLAYER_SCALE)
				.sub(shoulder(left))
				.normalize();
		// The hand hangs straight down from the shoulder, a little outwards.
		Vector3f resting = new Vector3f(left ? 1.0F : -1.0F, 9.0F, 0.0F).rotateZ(roll).normalize();
		return new Quaternionf().rotationTo(resting, reach);
	}
}
