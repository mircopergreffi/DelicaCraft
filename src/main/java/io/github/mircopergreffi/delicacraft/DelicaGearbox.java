package io.github.mircopergreffi.delicacraft;

/**
 * What the engine is heard doing: the gear and the revs of a three-speed automatic.
 *
 * <p>It only drives the sound; how the vehicle moves is up to {@link DelicaDynamics}. Without
 * sprinting the box stays in first. Sprinting lets it change up to second and then third, and it
 * changes back down as the vehicle slows. The vehicle gathers speed much faster than a real one,
 * so the box follows its own, slower, idea of the speed to give every gear time to be heard.
 *
 * <p>Speeds are in blocks per tick.
 */
public class DelicaGearbox {
	public static final int GEARS = 3;
	public static final float IDLE_RPM = 800;
	public static final float MAX_RPM = 3800;

	/** Revs per unit of speed in each gear. */
	private static final float[] RATIO = {6200, 4200, 3200};
	/** Speed above which the box leaves a gear for the next one up. */
	private static final double[] CHANGE_UP = {0.54, 0.77};
	/** Speed below which it goes back down to it. */
	private static final double[] CHANGE_DOWN = {0.42, 0.64};
	private static final double SPEED_RISE = 0.014;
	private static final double SPEED_FALL = 0.03;
	/** How far the torque converter lets the revs run ahead when pulling away. */
	private static final float CONVERTER_SLIP = 600;
	private static final float SPINNING_RPM = 2600;
	private static final float REV_RISE = 170;
	private static final float REV_FALL = 260;
	/** Ticks of eased-off engine while one gear is swapped for another. */
	private static final int SHIFT_TICKS = 6;

	private int gear = 1;
	private double speed;
	private float rpm = IDLE_RPM;
	private int shifting;

	/**
	 * @param roadSpeed how fast the vehicle is going, in either direction
	 * @param throttle whether the driver is pressing forwards or backwards
	 * @param sprinting whether the driver is holding sprint
	 * @param spinning whether the wheels turn without moving the vehicle
	 */
	public void tick(double roadSpeed, boolean throttle, boolean sprinting, boolean spinning) {
		double wanted = Math.abs(roadSpeed);
		this.speed += Math.clamp(wanted - this.speed, -SPEED_FALL, SPEED_RISE);

		if (this.shifting > 0) {
			this.shifting--;
		} else if (sprinting && throttle && this.gear < GEARS && this.speed > CHANGE_UP[this.gear - 1]) {
			this.gear++;
			this.shifting = SHIFT_TICKS;
		} else if (this.gear > 1 && this.speed < CHANGE_DOWN[this.gear - 2]) {
			this.gear--;
			this.shifting = SHIFT_TICKS;
		}

		float target = (float) this.speed * RATIO[this.gear - 1];
		if (throttle && this.gear == 1) {
			target += CONVERTER_SLIP * (float) Math.max(0.0, 1.0 - this.speed / 0.5);
		}
		if (spinning && throttle) {
			target = SPINNING_RPM;
		}
		target = Math.clamp(target, IDLE_RPM, MAX_RPM);
		this.rpm += Math.clamp(target - this.rpm, -REV_FALL, REV_RISE);
	}

	/** 1 to {@link #GEARS}. */
	public int gear() {
		return this.gear;
	}

	public float rpm() {
		return this.rpm;
	}

	public boolean isShifting() {
		return this.shifting > 0;
	}

	/** The recorded loops, each at its own engine speed. */
	public enum Layer {
		LOW("low", 1000),
		MID("mid", 1900),
		HIGH("high", 3000);

		private final String id;
		private final float recordedRpm;

		Layer(String id, float recordedRpm) {
			this.id = id;
			this.recordedRpm = recordedRpm;
		}

		public String id() {
			return this.id;
		}

		/** How much faster or slower to play the loop so that it sounds like these revs. */
		public float pitch(float rpm) {
			return Math.clamp(rpm / this.recordedRpm, 0.5F, 2.0F);
		}

		/** Share of this loop in the mix, 0 to 1; the powers of all loops always add up to 1. */
		public float weight(float rpm) {
			float low = 1 - fade(rpm, 1200, 1700);
			float high = fade(rpm, 2200, 2700);
			return (float) Math.sqrt(switch (this) {
				case LOW -> low;
				case MID -> 1 - low - high;
				case HIGH -> high;
			});
		}

		private static float fade(float value, float from, float to) {
			return Math.clamp((value - from) / (to - from), 0.0F, 1.0F);
		}
	}
}
