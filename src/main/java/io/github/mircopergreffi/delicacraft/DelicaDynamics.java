package io.github.mircopergreffi.delicacraft;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * How the Delica moves over the ground: a two-axle ("bicycle") vehicle model.
 *
 * <p>The vehicle keeps its momentum; nothing ties its direction of travel to where it points.
 * That comes only from the tyres: each axle resists sliding sideways, up to the grip of the
 * surface under it. Within that limit the Delica goes where it is steered. Beyond it, it slides,
 * which is what happens on ice, and at the back when the handbrake locks the rear wheels.
 *
 * <p>Units are blocks and ticks. In this class, steering and yaw rate are positive to the left.
 */
public class DelicaDynamics {
	/** Distance from the centre to each axle. */
	private static final double AXLE_DISTANCE = 1.4;
	private static final double WHEELBASE = 2 * AXLE_DISTANCE;
	/** Resistance to being rotated, per unit of mass (square of the radius of gyration). */
	private static final double YAW_INERTIA = 1.96;

	public static final double MAX_STEER = 35.0 * Math.PI / 180.0;
	private static final double STEER_RATE = 7.0 * Math.PI / 180.0;
	/** Cornering acceleration asked for at full lock; at speed the lock is reduced to this. */
	private static final double STEERED_CORNERING = 0.055;

	/** Most sideways acceleration one axle's tyres can give on a normal surface. */
	private static final double AXLE_GRIP = 0.04;
	/** How quickly a tyre that still grips removes sideways motion, per tick. */
	private static final double CORNERING_STIFFNESS = 0.8;
	private static final int SUBSTEPS = 4;

	private static final double ACCELERATION = 0.04;
	private static final double COASTING = 0.03;
	private static final double BRAKING = 0.08;
	/** Share of the grip the locked rear tyres keep, and the front ones as weight comes off them. */
	private static final double HANDBRAKE_GRIP = 0.15;
	private static final double HANDBRAKE_FRONT_GRIP = 0.6;
	/** With the rear loose, the yaw rate the driver can swing the vehicle round at, like a boat. */
	private static final double LOOSE_YAW_RATE = 0.085;
	private static final double LOOSE_YAW_RESPONSE = 0.16;
	private static final double HANDBRAKE_BRAKING = 0.012;
	private static final double MAX_YAW_RATE = 0.13;
	static final double MAX_SPEED = 3.1;
	/** Grip of a bare tyre on snow. */
	private static final double SNOW_GRIP = 0.4;

	private final DelicaEntity delica;
	private Vec3 velocity = Vec3.ZERO;
	private double yawRate;
	private double steerAngle;

	DelicaDynamics(DelicaEntity delica) {
		this.delica = delica;
	}

	/** Velocity over the ground. */
	public Vec3 velocity() {
		return this.velocity;
	}

	/** Speed in the direction the vehicle points, negative when reversing. */
	public double forwardSpeed() {
		return this.velocity.dot(forward(this.delica.getYRot()));
	}

	/** Angle of the front wheels, positive to the left, in radians. */
	public double steerAngle() {
		return this.steerAngle;
	}

	void stop() {
		this.velocity = Vec3.ZERO;
		this.yawRate = 0.0;
		this.steerAngle = 0.0;
	}

	/** What the ground did not let happen: drop the part of the velocity that ran into something. */
	void collide(Vec3 wanted, Vec3 allowed) {
		this.velocity = new Vec3(
				Math.abs(allowed.x - wanted.x) > 1.0E-6 ? allowed.x : this.velocity.x,
				0.0,
				Math.abs(allowed.z - wanted.z) > 1.0E-6 ? allowed.z : this.velocity.z);
	}

	/** Makes the vehicle creep straight ahead, as when hauling itself up a wall. */
	void crawl(double target, double slowest, double fastest) {
		double speed = Math.clamp(Math.abs(this.forwardSpeed()), slowest, fastest);
		this.velocity = forward(this.delica.getYRot()).scale(Math.copySign(speed, target));
	}

	/** The lock available at a speed: full when slow, less when fast, so that it stays drivable. */
	public static double steeringLock(double speed) {
		if (Math.abs(speed) < 0.1) {
			return MAX_STEER;
		}
		return Math.min(MAX_STEER, Math.atan(WHEELBASE * STEERED_CORNERING / (speed * speed)));
	}

	/**
	 * One tick of driving.
	 *
	 * @param target speed the throttle asks for
	 * @param steering -1, 0 or 1; positive is left
	 * @param grounded whether the tyres touch anything
	 * @param boost how many times the normal power the engine has, above 1 with NOS
	 * @return the change of yaw this tick in degrees, in Minecraft's sense (positive to the right)
	 */
	float tick(double target, int steering, boolean handbrake, boolean grounded, int boost) {
		Vec3 forward = forward(this.delica.getYRot());
		Vec3 left = new Vec3(forward.z, 0.0, -forward.x);
		double u = this.velocity.dot(forward);
		double v = this.velocity.dot(left);

		// While drifting the driver gets the full lock, to be able to counter-steer.
		boolean sliding = handbrake || Math.abs(v) > 0.08;
		double wantedSteer = steering * (sliding ? MAX_STEER : steeringLock(u));
		this.steerAngle += Math.clamp(wantedSteer - this.steerAngle, -STEER_RATE, STEER_RATE);

		if (!grounded) {
			this.yawRate *= 0.95;
			this.velocity = this.velocity.scale(0.99);
			return yawChange(this.yawRate);
		}

		double frontGrip = this.gripUnder(0);
		double rearGrip = this.gripUnder(2);
		double grip = (frontGrip + rearGrip) / 2;
		// How loose the back end is, from 0 (planted) to 1.
		double looseness = 1.0 - (handbrake ? rearGrip * HANDBRAKE_GRIP : rearGrip);

		// Engine and brakes
		double rate = target == 0.0 ? COASTING * grip
				: target * u < 0.0 ? BRAKING * grip
				: ACCELERATION * Math.max(grip, 0.25) * boost; // wheelspin on slippery ground
		if (handbrake) {
			rate *= 0.25;
			u -= Math.copySign(Math.min(Math.abs(u), HANDBRAKE_BRAKING * rearGrip), u);
			rearGrip *= HANDBRAKE_GRIP;
			frontGrip *= HANDBRAKE_FRONT_GRIP;
		}
		u += Math.clamp(target - u, -rate, rate);

		// Tyres
		double dt = 1.0 / SUBSTEPS;
		double sin = Math.sin(this.steerAngle);
		double cos = Math.cos(this.steerAngle);
		for (int step = 0; step < SUBSTEPS; step++) {
			// Sideways speed of each axle, as seen by its wheels.
			double frontSlip = -u * sin + (v + this.yawRate * AXLE_DISTANCE) * cos;
			double rearSlip = v - this.yawRate * AXLE_DISTANCE;
			double front = tyreForce(frontSlip, AXLE_GRIP * frontGrip) * dt;
			double rear = tyreForce(rearSlip, AXLE_GRIP * rearGrip) * dt;

			u -= front * sin;
			v += front * cos + rear;
			this.yawRate += AXLE_DISTANCE * (front * cos - rear) / YAW_INERTIA;
		}
		// With little to hold the tail, steering swings the nose round while the momentum carries
		// on, as it does in a boat.
		double swing = steering * Math.copySign(Math.min(LOOSE_YAW_RATE, Math.abs(u) * 0.25), u);
		this.yawRate += (swing - this.yawRate) * LOOSE_YAW_RESPONSE * looseness * (steering == 0 ? 0.0 : 1.0);
		this.yawRate = Math.clamp(this.yawRate, -MAX_YAW_RATE, MAX_YAW_RATE);

		// The velocity stays put in the world while the vehicle turns beneath it.
		this.velocity = forward.scale(u).add(left.scale(v));
		double speed = this.velocity.horizontalDistance();
		if (speed > MAX_SPEED) {
			this.velocity = this.velocity.scale(MAX_SPEED / speed);
		}
		return yawChange(this.yawRate);
	}

	/** Cancels the rotation, when turning would swing the vehicle into something. */
	void stopTurning() {
		this.yawRate = 0.0;
	}

	private static double tyreForce(double slip, double limit) {
		return Math.clamp(-slip * CORNERING_STIFFNESS, -limit, limit);
	}

	private static float yawChange(double yawRate) {
		return (float) -yawRate * Mth.RAD_TO_DEG;
	}

	private static Vec3 forward(float yaw) {
		return Vec3.directionFromRotation(0.0F, yaw);
	}

	/**
	 * Grip under an axle, from 1 (normal ground) down to 0.1: the slipperiness of the blocks under
	 * its two wheels, and for snow whether the wheel wears a chain.
	 *
	 * @param firstWheel 0 for the front axle, 2 for the rear one
	 */
	private double gripUnder(int firstWheel) {
		float yaw = this.delica.getYRot() * Mth.DEG_TO_RAD;
		double total = 0.0;
		int wheels = 0;

		for (int wheel = firstWheel; wheel < firstWheel + 2; wheel++) {
			if (this.delica.isWheelOnSnow(wheel)) {
				total += this.delica.hasChain(wheel) ? 1.0 : SNOW_GRIP;
				wheels++;
				continue;
			}
			double[] offset = DelicaAttitude.WHEELS[wheel];
			Vec3 at = this.delica.position().add(new Vec3(offset[0], -0.1, offset[1]).yRot(-yaw));
			BlockState state = this.delica.level().getBlockState(BlockPos.containing(at));
			if (!state.isAir()) {
				float slipperiness = state.getBlock().getFriction(); // 0.6 normally, 0.98 for ice
				total += Math.clamp(1.0 - (slipperiness - 0.6) / (0.98 - 0.6) * 0.85, 0.1, 1.0);
				wheels++;
			}
		}
		return wheels == 0 ? 1.0 : total / wheels;
	}
}
