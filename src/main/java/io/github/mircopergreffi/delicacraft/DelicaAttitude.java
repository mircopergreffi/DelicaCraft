package io.github.mircopergreffi.delicacraft;

import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * How the Delica leans: pitch and roll, in two layers.
 *
 * <ul>
 * <li>The <b>wheels</b> each hang on a long-travel suspension, reaching down or tucking up to stay
 * on the ground, and turn at the speed the ground passes under them.</li>
 * <li>The <b>chassis</b> follows the ground and the slope of a climb or a fall, less steeply than
 * the ground itself because the suspension takes up the difference.</li>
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
	public static final double WHEEL_RADIUS = 7.0 / 16.0;
	/** Wheels in the order front left, front right, rear left, rear right: x (left), z (forward). */
	static final double[][] WHEELS = {
			{HALF_TRACK, 23.0 / 16.0}, {-HALF_TRACK, 23.0 / 16.0},
			{HALF_TRACK, -22.0 / 16.0}, {-HALF_TRACK, -22.0 / 16.0},
	};
	/** Surface speed of a wheel spinning on snow, in blocks per tick. */
	private static final double WHEELSPIN_SPEED = 0.35;
	/** How far a wheel can move from its resting place, in blocks. */
	public static final double TRAVEL_UP = 0.25;
	public static final double TRAVEL_DOWN = 0.75;

	private static final float CLIMB_PITCH = 35.0F;
	private static final float FALL_PITCH = 25.0F;
	private static final float MAX_GROUND_ROLL = 20.0F;
	private static final float MAX_CORNERING_ROLL = 8.0F;
	/** Share of the ground's slope that the chassis takes on; the suspension absorbs the rest. */
	private static final float PITCH_FOLLOW = 0.7F;
	private static final float ROLL_FOLLOW = 0.6F;
	/** How far the chassis may hang below or ride above the collision box. */
	private static final double MAX_SAG = 0.5;
	/** How far below and above the vehicle a wheel looks for ground. */
	private static final double REACH_DOWN = 1.5;
	private static final double REACH_UP = 1.1;

	private final DelicaEntity delica;

	private final Spring groundPitch = new Spring(0.2F, 0.45F);
	private final Spring groundRoll = new Spring(0.2F, 0.45F);
	// Softer and less damped, so the body overshoots a little.
	private final Spring leanPitch = new Spring(0.15F, 0.65F);
	private final Spring leanRoll = new Spring(0.15F, 0.65F);

	/** Body bounce, in sixteenths of a block. */
	private final Spring heave = new Spring(0.2F, 0.7F);
	private final float[] travel = new float[4];
	private final float[] previousTravel = new float[4];
	/** Rotation of each wheel, in radians. */
	private final double[] spin = new double[4];
	private final double[] previousSpin = new double[4];
	/** Angle of the front wheels as a share of full lock, from -1 (left) to 1 (right). */
	private float steering;
	private float previousSteering;
	/** Height gained in the current climb. */
	private double climbed;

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

	/** How far the body has bounced on its springs, in blocks. */
	public double heave(float partialTicks) {
		return this.heave.get(partialTicks) / 16.0;
	}

	/** Height of a wheel relative to its resting place; wheels are front left, front right, rear left, rear right. */
	public float travel(int wheel, float partialTicks) {
		return Mth.lerp(partialTicks, this.previousTravel[wheel], this.travel[wheel]);
	}

	/** Angle a wheel has rolled through, in radians, growing when driving forward. */
	public float spin(int wheel, float partialTicks) {
		return (float) Mth.lerp(partialTicks, this.previousSpin[wheel], this.spin[wheel]);
	}

	public float steering(float partialTicks) {
		return Mth.lerp(partialTicks, this.previousSteering, this.steering);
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
		return new Vec3(rolledX, pitchedY + AXLE_HEIGHT + this.offset + this.heave(1.0F), pitchedZ);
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
		double[] ground = new double[4];
		for (int wheel = 0; wheel < 4; wheel++) {
			ground[wheel] = this.groundUnder(WHEELS[wheel][0], WHEELS[wheel][1]);
		}
		double frontLeft = ground[0];
		double frontRight = ground[1];
		double rearLeft = ground[2];
		double rearRight = ground[3];

		float pitch;
		float roll;
		boolean climbing = rise > 0.02;
		this.climbed = climbing ? this.climbed + rise : 0.0;
		double nearest = Math.max(Math.max(frontLeft, frontRight), Math.max(rearLeft, rearRight));
		// No ground within reach of any wheel: in the air, or balanced on the belly on an edge.
		boolean airborne = !climbing && nearest < -0.25;
		boolean falling = airborne && rise < -0.02;
		if (climbing) {
			// Driving up a wall, the leading end is the high one.
			// The taller the climb, the further the nose lifts; a single block barely tips it.
			pitch = this.direction * CLIMB_PITCH * (float) Math.clamp((this.climbed - 0.4) / 1.4, 0.15, 1.0);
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
			pitch = PITCH_FOLLOW * (float) Math.atan2(front - rear, 2 * HALF_WHEELBASE) * Mth.RAD_TO_DEG;
			roll = Math.clamp(ROLL_FOLLOW * (float) Math.atan2(left - right, 2 * HALF_TRACK) * Mth.RAD_TO_DEG,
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
		// The body lags behind the wheels on bumps and compresses on landing.
		this.heave.pull(0.0F);
		this.heave.kick((float) Math.clamp((this.lastRise - rise) * 4.0, -1.5, 1.5));
		if (this.climbed > 1.0) {
			// Off-road: the body rocks as the wheels scrabble for grip.
			int age = this.delica.tickCount;
			this.leanRoll.kick(1.4F * Mth.sin(age * 1.3F));
			this.leanPitch.kick(0.7F * Mth.sin(age * 0.8F));
		}
		this.lastForwardSpeed = forwardSpeed;
		this.lastRise = rise;

		// Height: rest the chassis on whichever wheel touches first.
		double previousHeight = this.offset;
		double sinPitch = Mth.sin(this.groundPitch.get(1.0F) * Mth.DEG_TO_RAD);
		double sinRoll = Mth.sin(this.groundRoll.get(1.0F) * Mth.DEG_TO_RAD);
		// The collision box can be up on a ledge before the wheels are, so the chassis may sag below
		// it to keep them down. It rides at the average of the four wheels, but never so low that
		// one would have to tuck up further than it can. With no ground near, it stays put.
		double wanted = 0.0;
		if (climbing || nearest > -1.2) {
			double sum = 0.0;
			double highest = -REACH_DOWN;
			for (int wheel = 0; wheel < 4; wheel++) {
				double need = ground[wheel] - tiltedHeight(wheel, sinPitch, sinRoll);
				sum += Math.max(need, -MAX_SAG);
				highest = Math.max(highest, need);
			}
			wanted = Math.clamp(Math.max(sum / 4, highest - TRAVEL_UP), -MAX_SAG, MAX_SAG);
		}
		this.previousOffset = previousHeight;
		this.offset += (wanted - this.offset) * 0.5;

		// Each wheel reaches for the ground under it, as far as its suspension allows.
		for (int wheel = 0; wheel < 4; wheel++) {
			double reach = ground[wheel] - this.offset - tiltedHeight(wheel, sinPitch, sinRoll);
			this.previousTravel[wheel] = this.travel[wheel];
			this.travel[wheel] += ((float) Math.clamp(reach, -TRAVEL_DOWN, TRAVEL_UP) - this.travel[wheel]) * 0.6F;
		}

		this.turnWheels(forwardSpeed, climbing ? rise : 0.0, turned);

		this.previousSteering = this.steering;
		float lock = (float) (-this.delica.getSteerAngle(forwardSpeed) / DelicaDynamics.MAX_STEER);
		this.steering += (lock - this.steering) * 0.6F;
	}

	/** Rolls the wheels by the distance the ground moved under them this tick. */
	private void turnWheels(double forwardSpeed, double climbSpeed, float turned) {
		// Up a wall the wheels roll over its face, so the climb counts as distance too.
		double speed = forwardSpeed + this.direction * climbSpeed;
		// Turning, the outer side travels further than the inner one.
		double turning = turned * Mth.DEG_TO_RAD * HALF_TRACK;

		// Stuck in the snow, the wheels turn freely under the throttle.
		int throttle = this.delica.hasPower() && this.delica.isStuck(Math.abs(speed)) ? this.delica.getThrottle() : 0;
		if (throttle != 0 && this.delica.level().isClientSide()) {
			this.sprayFromRearWheels(throttle);
		}

		if (this.delica.level().isClientSide()) {
			this.smokeFromDamage();
		}
		if (this.delica.getNosLevel() > 0 && this.delica.level().isClientSide()) {
			this.flamesFromExhaust();
		}

		for (int wheel = 0; wheel < 4; wheel++) {
			boolean locked = wheel >= 2 && this.delica.isHandbrakeOn();
			double step = locked ? 0.0
					: throttle != 0 ? throttle * WHEELSPIN_SPEED / WHEEL_RADIUS
					: (wheel % 2 == 0 ? speed + turning : speed - turning) / WHEEL_RADIUS;
			double angle = this.spin[wheel] % (2 * Math.PI);
			this.previousSpin[wheel] = angle;
			this.spin[wheel] = angle + step;
		}
	}

	/** Past half damage the exhaust smokes; past three quarters the engine does too. */
	private void smokeFromDamage() {
		float damage = this.delica.getDamageShare();
		if (damage <= 0.5F) {
			return;
		}
		float yaw = this.delica.getYRot() * Mth.DEG_TO_RAD;
		int age = this.delica.tickCount;
		Vec3 back = Vec3.directionFromRotation(0.0F, this.delica.getYRot()).scale(-0.05);
		if (age % 2 == 0) {
			Vec3 pipe = this.delica.position().add(new Vec3(-0.6, 0.5, -2.45).yRot(-yaw));
			this.delica.level().addParticle(ParticleTypes.LARGE_SMOKE, pipe.x, pipe.y, pipe.z, back.x, 0.02, back.z);
		}
		if (damage > 0.75F && age % 3 == 0) {
			Vec3 bonnet = this.delica.position().add(new Vec3((age % 9 - 4) * 0.12, 1.55, 1.95).yRot(-yaw));
			this.delica.level().addParticle(ParticleTypes.CAMPFIRE_COSY_SMOKE, bonnet.x, bonnet.y, bonnet.z, 0.0, 0.05, 0.0);
		}
	}

	private void flamesFromExhaust() {
		Vec3 back = Vec3.directionFromRotation(0.0F, this.delica.getYRot()).scale(-0.2);
		Vec3 pipe = this.delica.position()
				.add(new Vec3(-0.6, 0.5, -2.45).yRot(-this.delica.getYRot() * Mth.DEG_TO_RAD));
		this.delica.level().addParticle(ParticleTypes.SOUL_FIRE_FLAME, pipe.x, pipe.y, pipe.z, back.x, 0.01, back.z);
	}

	private void sprayFromRearWheels(int throttle) {
		Vec3 back = Vec3.directionFromRotation(0.0F, this.delica.getYRot()).scale(-throttle * 0.15);
		for (int wheel = 2; wheel < 4; wheel++) {
			Vec3 at = this.delica.position()
					.add(new Vec3(WHEELS[wheel][0], 0.15, WHEELS[wheel][1]).yRot(-this.delica.getYRot() * Mth.DEG_TO_RAD));
			this.delica.level().addParticle(ParticleTypes.SNOWFLAKE, at.x, at.y, at.z, back.x, 0.08, back.z);
		}
	}

	/** Height of a wheel's resting place above the vehicle once the chassis is tipped. */
	private static double tiltedHeight(int wheel, double sinPitch, double sinRoll) {
		return WHEELS[wheel][1] * sinPitch + WHEELS[wheel][0] * sinRoll;
	}

	/**
	 * Height the bottom of a round wheel would rest at, relative to the vehicle: it starts riding
	 * up a step before its centre gets there.
	 */
	private double groundUnder(double left, double forward) {
		double highest = -REACH_DOWN;
		for (double along : new double[] {-0.35, -0.2, 0.0, 0.2, 0.35}) {
			double curve = WHEEL_RADIUS - Math.sqrt(WHEEL_RADIUS * WHEEL_RADIUS - along * along);
			highest = Math.max(highest, this.groundAt(left, forward + along) - curve);
		}
		return highest;
	}

	/** Height of the ground at a point, relative to the vehicle, within reach. */
	private double groundAt(double left, double forward) {
		Vec3 wheel = this.delica.position()
				.add(new Vec3(left, 0.0, forward).yRot(-this.delica.getYRot() * Mth.DEG_TO_RAD));
		double y = this.delica.getY();
		AABB column = new AABB(wheel.x - 0.1, y - REACH_DOWN, wheel.z - 0.1, wheel.x + 0.1, y + REACH_UP, wheel.z + 0.1);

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
