package io.github.mircopergreffi.delicacraft;

import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * How the Delica leans: pitch and roll, in two layers.
 *
 * <ul>
 * <li>The <b>chassis</b> (the wheels) follows the ground and the slope of a climb or a fall.</li>
 * <li>The <b>body</b> sits on springs on top of it: it rolls out of corners, squats under
 * throttle, dives under braking and bounces when landing.</li>
 * </ul>
 *
 * <p>This only affects how the vehicle and its riders are placed and drawn, never collision.
 * Every side works it out from how the entity moves, so nothing needs to be sent over the network.
 *
 * <p>Angles are in degrees. Positive pitch is nose up, positive roll is left side up.
 */
public class DelicaAttitude {
	/** Height of the axles, which the vehicle tips around. */
	public static final double AXLE_HEIGHT = 0.44;
	private static final double HALF_WHEELBASE = 1.4;
	private static final double HALF_TRACK = 1.0;

	private static final float CLIMB_PITCH = 35.0F;
	private static final float FALL_PITCH = 25.0F;
	private static final float MAX_GROUND_ROLL = 20.0F;
	private static final float MAX_CORNERING_ROLL = 8.0F;
	/** How far below the vehicle a wheel looks for ground. */
	private static final double REACH_DOWN = 1.5;
	private static final double REACH_UP = 0.6;

	private final DelicaEntity delica;

	private final Spring groundPitch = new Spring(0.2F, 0.45F);
	private final Spring groundRoll = new Spring(0.2F, 0.45F);
	// Softer and less damped, so the body overshoots a little.
	private final Spring leanPitch = new Spring(0.15F, 0.65F);
	private final Spring leanRoll = new Spring(0.15F, 0.65F);

	/** Vertical offset that keeps the wheels on the ground while tipped. */
	private double offset;
	private double previousOffset;

	private Vec3 lastPosition;
	private double lastForwardSpeed;
	private double lastRise;
	private float direction = 1.0F;

	DelicaAttitude(DelicaEntity delica) {
		this.delica = delica;
	}

	public float chassisPitch(float partialTicks) {
		return this.groundPitch.get(partialTicks);
	}

	public float chassisRoll(float partialTicks) {
		return this.groundRoll.get(partialTicks);
	}

	public float bodyPitch(float partialTicks) {
		return this.groundPitch.get(partialTicks) + this.leanPitch.get(partialTicks);
	}

	public float bodyRoll(float partialTicks) {
		return this.groundRoll.get(partialTicks) + this.leanRoll.get(partialTicks);
	}

	public double offset(float partialTicks) {
		return Mth.lerp(partialTicks, this.previousOffset, this.offset);
	}

	/** Moves a point fixed to the body (x left, y up, z forward) to where the tilted body has it. */
	public Vec3 tilt(Vec3 point) {
		float pitch = this.bodyPitch(1.0F) * Mth.DEG_TO_RAD;
		float roll = this.bodyRoll(1.0F) * Mth.DEG_TO_RAD;
		double x = point.x;
		double y = point.y - AXLE_HEIGHT;
		double rolledX = x * Mth.cos(roll) - y * Mth.sin(roll);
		double rolledY = x * Mth.sin(roll) + y * Mth.cos(roll);
		double pitchedY = point.z * Mth.sin(pitch) + rolledY * Mth.cos(pitch);
		double pitchedZ = point.z * Mth.cos(pitch) - rolledY * Mth.sin(pitch);
		return new Vec3(rolledX, pitchedY + AXLE_HEIGHT + this.offset, pitchedZ);
	}

	/** Call once per tick, after the vehicle has moved; {@code turned} is the change in yaw. */
	void tick(float turned) {
		Vec3 position = this.delica.position();
		Vec3 moved = this.lastPosition == null ? Vec3.ZERO : position.subtract(this.lastPosition);
		this.lastPosition = position;
		if (moved.lengthSqr() > 16.0) {
			moved = Vec3.ZERO; // teleported
		}

		double forwardSpeed = moved.dot(Vec3.directionFromRotation(0.0F, this.delica.getYRot()));
		double rise = moved.y;
		if (Math.abs(forwardSpeed) > 0.02) {
			this.direction = (float) Math.signum(forwardSpeed);
		}

		// Ground under each wheel, relative to the vehicle.
		double frontLeft = this.groundAt(HALF_TRACK, HALF_WHEELBASE);
		double frontRight = this.groundAt(-HALF_TRACK, HALF_WHEELBASE);
		double rearLeft = this.groundAt(HALF_TRACK, -HALF_WHEELBASE);
		double rearRight = this.groundAt(-HALF_TRACK, -HALF_WHEELBASE);

		float pitch;
		float roll;
		boolean climbing = rise > 0.02;
		double nearest = Math.max(Math.max(frontLeft, frontRight), Math.max(rearLeft, rearRight));
		// No ground within reach of any wheel: in the air, or balanced on the belly on an edge.
		boolean airborne = !climbing && nearest < -0.25;
		boolean falling = airborne && rise < -0.02;
		if (climbing) {
			// Driving up a wall, the leading end is the high one.
			pitch = this.direction * CLIMB_PITCH * (float) Math.min(1.0, rise / 0.15);
			roll = 0.0F;
		} else if (airborne) {
			// Keep the angle it left the ground with, and let a fall tip the leading end further down.
			pitch = this.groundPitch.get(1.0F);
			if (falling) {
				float dive = -this.direction * FALL_PITCH * (float) Math.clamp(-rise / 0.4, 0.4, 1.0);
				pitch = this.direction > 0 ? Math.min(pitch, dive) : Math.max(pitch, dive);
			}
			roll = 0.0F;
		} else {
			double front = (frontLeft + frontRight) / 2;
			double rear = (rearLeft + rearRight) / 2;
			double left = (frontLeft + rearLeft) / 2;
			double right = (frontRight + rearRight) / 2;
			pitch = (float) Math.atan2(front - rear, 2 * HALF_WHEELBASE) * Mth.RAD_TO_DEG;
			roll = Math.clamp((float) Math.atan2(left - right, 2 * HALF_TRACK) * Mth.RAD_TO_DEG,
					-MAX_GROUND_ROLL, MAX_GROUND_ROLL);
		}
		this.groundPitch.pull(Math.clamp(pitch, -CLIMB_PITCH, CLIMB_PITCH));
		this.groundRoll.pull(roll);

		// Body on its springs
		double acceleration = forwardSpeed - this.lastForwardSpeed;
		this.leanPitch.pull(Math.clamp((float) acceleration * 60.0F, -5.0F, 4.0F));
		// Turning right (yaw increasing) throws the body to the left.
		this.leanRoll.pull(Math.clamp((float) (-turned * forwardSpeed * 2.0), -MAX_CORNERING_ROLL, MAX_CORNERING_ROLL));
		if (this.lastRise < -0.15 && rise > -0.02) {
			this.leanPitch.kick((float) Math.max(this.lastRise * 8.0, -4.0)); // landing
		}
		this.lastForwardSpeed = forwardSpeed;
		this.lastRise = rise;

		// Height: rest the chassis on whichever wheel touches first.
		double sinPitch = Mth.sin(this.groundPitch.get(1.0F) * Mth.DEG_TO_RAD);
		double sinRoll = Mth.sin(this.groundRoll.get(1.0F) * Mth.DEG_TO_RAD);
		double wanted;
		if (climbing || airborne) {
			wanted = HALF_WHEELBASE * Math.abs(sinPitch);
		} else {
			double pitched = HALF_WHEELBASE * sinPitch;
			double rolled = HALF_TRACK * sinRoll;
			wanted = Math.max(
					Math.max(frontLeft - pitched - rolled, frontRight - pitched + rolled),
					Math.max(rearLeft + pitched - rolled, rearRight + pitched + rolled));
			wanted = Math.clamp(wanted, -0.8, 0.8);
		}
		this.previousOffset = this.offset;
		this.offset += (wanted - this.offset) * 0.5;
	}

	/** Height of the ground below a wheel, relative to the vehicle, within the wheel's reach. */
	private double groundAt(double left, double forward) {
		Vec3 wheel = this.delica.position()
				.add(new Vec3(left, 0.0, forward).yRot(-this.delica.getYRot() * Mth.DEG_TO_RAD));
		double y = this.delica.getY();
		AABB column = new AABB(wheel.x - 0.15, y - REACH_DOWN, wheel.z - 0.15, wheel.x + 0.15, y + REACH_UP, wheel.z + 0.15);

		double highest = -REACH_DOWN;
		for (VoxelShape shape : this.delica.level().getBlockCollisions(this.delica, column)) {
			highest = Math.max(highest, shape.max(Direction.Axis.Y) - y);
		}
		return Math.min(highest, REACH_UP);
	}

	/** A damped spring chasing a target value. */
	private static final class Spring {
		private final float stiffness;
		private final float retention;
		private float value;
		private float previous;
		private float velocity;

		Spring(float stiffness, float retention) {
			this.stiffness = stiffness;
			this.retention = retention;
		}

		void pull(float target) {
			this.previous = this.value;
			this.velocity = this.velocity * this.retention + (target - this.value) * this.stiffness;
			this.value += this.velocity;
		}

		void kick(float amount) {
			this.velocity += amount;
		}

		float get(float partialTicks) {
			return Mth.lerp(partialTicks, this.previous, this.value);
		}
	}
}
