package io.github.mircopergreffi.delicacraft;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.InterpolationHandler;
import net.minecraft.world.entity.LinearInterpolationHandler;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.DismountHelper;
import net.minecraft.world.entity.vehicle.VehicleEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The drivable Delica.
 *
 * <p>Minecraft hitboxes are square and cannot rotate, so the long body is covered by three
 * boxes (rear, centre, front) that follow the yaw. The centre one is the entity's own
 * hitbox. Movement is clipped against all three before it is applied.
 *
 * <p>As with boats, the driver's client simulates the movement. Without a driver the server does.
 *
 * <p>Local coordinates used here: x points to the vehicle's left, z to its front.
 */
public class DelicaEntity extends VehicleEntity {
	public static final int SEAT_COUNT = 6;
	public static final int DRIVER_SEAT = 0;

	/** Width of each collision box, and the hitbox size. */
	public static final float WIDTH = 2.25F;
	public static final float HEIGHT = 2.5F;
	/** Distance from the centre to the middle of the front and rear collision boxes. */
	private static final double END_OFFSET = 1.125;

	/** Seat positions; rows of two, right-hand drive, so seat 0 (driver) is front right. */
	private static final Vec3[] SEATS = {
			new Vec3(-0.5, 0.97, 0.70), new Vec3(0.5, 0.97, 0.70),
			new Vec3(-0.5, 0.97, -0.30), new Vec3(0.5, 0.97, -0.30),
			new Vec3(-0.5, 0.97, -1.30), new Vec3(0.5, 0.97, -1.30),
	};

	// Speeds are in blocks per tick: 0.5 = 10 m/s.
	public static final double CRUISE_SPEED = 0.5;
	public static final double SPRINT_SPEED = 1.0;
	private static final double REVERSE_SPEED = 0.25;
	private static final double ACCELERATION = 0.04;
	private static final double COASTING = 0.03;
	private static final double BRAKING = 0.08;
	private static final float TURN_RATE = 4.0F;
	private static final float TURN_RESPONSE = 1.5F;

	/** Tallest wall the Delica can drive up, in blocks. */
	public static final double CLIMB_HEIGHT = 3.0;
	private static final double CLIMB_SPEED = 0.25;
	private static final double CLIMB_STEP = 0.125;

	private static final List<EntityDataAccessor<Integer>> DATA_SEATS = List.of(
			defineSeat(), defineSeat(), defineSeat(), defineSeat(), defineSeat(), defineSeat());

	/** Height of a seated rider's hips above the seat point; riders tip around their hips. */
	private static final Vec3 HIPS = new Vec3(0.0, 0.1, 0.0);

	private final DelicaAttitude attitude = new DelicaAttitude(this);
	private Input input = Input.EMPTY;
	private double speed;
	private float yawVelocity;
	private float yawDelta;
	private float previousYaw = Float.NaN;
	/** Height of the ground the current climb started from. */
	private double climbBase = Double.NaN;
	/** Height being climbed to, or NaN when not climbing. */
	private double climbTarget = Double.NaN;
	private int hoverTicks;
	private int submergedTicks;
	private int requestedSeat = -1;
	private final Map<UUID, Integer> savedSeats = new HashMap<>();
	private final Map<UUID, Integer> leftSeats = new HashMap<>();

	public DelicaEntity(EntityType<? extends DelicaEntity> type, Level level) {
		super(type, level);
		this.blocksBuilding = true;
	}

	private static EntityDataAccessor<Integer> defineSeat() {
		return SynchedEntityData.defineId(DelicaEntity.class, EntityDataSerializers.INT);
	}

	@Override
	protected void defineSynchedData(SynchedEntityData.Builder builder) {
		super.defineSynchedData(builder);
		DATA_SEATS.forEach(seat -> builder.define(seat, -1));
	}

	// ------------------------------------------------------------------ seats

	/** Seat index of a passenger, or -1. */
	public int getSeatOf(Entity passenger) {
		for (int seat = 0; seat < SEAT_COUNT; seat++) {
			if (this.entityData.get(DATA_SEATS.get(seat)) == passenger.getId()) {
				return seat;
			}
		}
		return -1;
	}

	public Entity getPassengerInSeat(int seat) {
		int id = this.entityData.get(DATA_SEATS.get(seat));
		for (Entity passenger : this.getPassengers()) {
			if (passenger.getId() == id) {
				return passenger;
			}
		}
		return null;
	}

	/** The free seat closest to where the player is standing, so you sit at the door you use. */
	public int findSeatFor(Entity player) {
		Vec3 local = player.position().subtract(this.position()).yRot(this.getYRot() * Mth.DEG_TO_RAD);
		double z = Math.clamp(local.z, SEATS[SEAT_COUNT - 1].z, SEATS[0].z);
		int best = -1;
		double bestDistance = Double.MAX_VALUE;

		for (int seat = 0; seat < SEAT_COUNT; seat++) {
			if (this.getPassengerInSeat(seat) != null) {
				continue;
			}
			double distance = Mth.square(SEATS[seat].x - local.x) + Mth.square(SEATS[seat].z - z);
			if (distance < bestDistance) {
				best = seat;
				bestDistance = distance;
			}
		}
		return best;
	}

	@Override
	protected boolean canAddPassenger(Entity passenger) {
		return passenger instanceof Player
				&& this.getPassengers().size() < SEAT_COUNT
				&& !this.isEyeInFluid(FluidTags.WATER);
	}

	@Override
	protected void addPassenger(Entity passenger) {
		super.addPassenger(passenger);

		if (!this.level().isClientSide()) {
			Integer saved = this.savedSeats.remove(passenger.getUUID());
			int seat = this.requestedSeat >= 0 ? this.requestedSeat : saved != null ? saved : -1;
			if (seat < 0 || this.getPassengerInSeat(seat) != null) {
				seat = this.findSeatFor(passenger);
			}
			if (seat >= 0) {
				this.entityData.set(DATA_SEATS.get(seat), passenger.getId());
			}
		}
	}

	@Override
	protected void removePassenger(Entity passenger) {
		int seat = this.getSeatOf(passenger);
		if (seat == DRIVER_SEAT) {
			this.input = Input.EMPTY;
		}
		super.removePassenger(passenger);

		if (!this.level().isClientSide() && seat >= 0) {
			this.leftSeats.put(passenger.getUUID(), seat);
			this.entityData.set(DATA_SEATS.get(seat), -1);
		}
	}

	/** Only the driver's seat controls the vehicle, however long the others have been aboard. */
	@Override
	public LivingEntity getControllingPassenger() {
		return this.getPassengerInSeat(DRIVER_SEAT) instanceof Player driver ? driver : null;
	}

	@Override
	public InteractionResult interact(Player player, InteractionHand hand, Vec3 location) {
		InteractionResult result = super.interact(player, hand, location);
		if (result != InteractionResult.PASS) {
			return result;
		}
		if (player.isSecondaryUseActive() || this.getPassengers().size() >= SEAT_COUNT) {
			return InteractionResult.PASS;
		}
		if (this.level().isClientSide()) {
			return InteractionResult.SUCCESS;
		}

		this.requestedSeat = this.findSeatFor(player);
		boolean mounted = player.startRiding(this);
		this.requestedSeat = -1;
		return mounted ? InteractionResult.SUCCESS : InteractionResult.PASS;
	}

	@Override
	protected Vec3 getPassengerAttachmentPoint(Entity passenger, net.minecraft.world.entity.EntityDimensions dimensions, float scale) {
		// The seat can briefly be unknown on a client, before the synced data arrives.
		Vec3 seat = SEATS[Math.max(0, this.getSeatOf(passenger))];
		seat = this.attitude.tilt(seat.add(HIPS)).subtract(HIPS);
		return seat.yRot(-this.getYRot() * Mth.DEG_TO_RAD);
	}

	@Override
	protected void positionRider(Entity passenger, Entity.MoveFunction moveFunction) {
		super.positionRider(passenger, moveFunction);
		if (passenger.isLocalInstanceAuthoritative()) {
			passenger.setYRot(passenger.getYRot() + this.yawDelta);
			passenger.setYHeadRot(passenger.getYHeadRot() + this.yawDelta);
		}
		this.clampRotation(passenger);
	}

	/** Keeps a seated player facing within 105 degrees of the front, as in a boat. */
	private float clampRotation(Entity passenger) {
		passenger.setYBodyRot(this.getYRot());
		float turned = Mth.wrapDegrees(passenger.getYRot() - this.getYRot());
		float correction = Math.clamp(turned, -105.0F, 105.0F) - turned;
		passenger.setYRot(passenger.getYRot() + correction);
		passenger.setYHeadRot(passenger.getYRot());
		return correction;
	}

	@Override
	public void onPassengerTurned(Entity passenger) {
		passenger.yRotO += this.clampRotation(passenger);
	}

	@Override
	public Vec3 getDismountLocationForPassenger(LivingEntity passenger) {
		int seat = this.leftSeats.getOrDefault(passenger.getUUID(), DRIVER_SEAT);
		double side = Math.signum(SEATS[seat].x);

		// Step out of the door next to the seat; if it is blocked, try the other side.
		for (double direction : new double[] {side, -side}) {
			Vec3 offset = new Vec3(direction * (WIDTH / 2 + 0.5), 0.0, SEATS[seat].z).yRot(-this.getYRot() * Mth.DEG_TO_RAD);
			for (int dy : new int[] {0, -1, 1}) {
				BlockPos pos = BlockPos.containing(this.getX() + offset.x, this.getY() + dy + 0.01, this.getZ() + offset.z);
				double floor = this.level().getBlockFloorHeight(pos);
				if (!DismountHelper.isBlockFloorValid(floor)) {
					continue;
				}
				Vec3 target = new Vec3(this.getX() + offset.x, pos.getY() + floor, this.getZ() + offset.z);
				for (Pose pose : passenger.getDismountPoses()) {
					if (DismountHelper.canDismountTo(this.level(), target, passenger, pose)) {
						passenger.setPose(pose);
						return target;
					}
				}
			}
		}
		return super.getDismountLocationForPassenger(passenger);
	}

	// --------------------------------------------------------------- movement

	/** Called by the client with the driver's keys. */
	public void setInput(Input input) {
		this.input = input;
	}

	/** Pitch and roll. */
	public DelicaAttitude getAttitude() {
		return this.attitude;
	}

	/** Current speed in blocks per tick, negative when reversing. Only known to the simulating side. */
	public double getSpeed() {
		return this.speed;
	}

	@Override
	public void tick() {
		if (this.getHurtTime() > 0) {
			this.setHurtTime(this.getHurtTime() - 1);
		}
		if (this.getDamage() > 0.0F) {
			this.setDamage(this.getDamage() - 1.0F);
		}

		super.tick();

		if (this.isLocalInstanceAuthoritative()) {
			this.drive();
		} else {
			this.speed = 0.0;
			this.yawVelocity = 0.0F;
			this.climbBase = Double.NaN;
			this.climbTarget = Double.NaN;
			this.setDeltaMovement(Vec3.ZERO);
		}

		this.applyEffectsFromBlocks();

		this.yawDelta = Float.isNaN(this.previousYaw) ? 0.0F : Mth.wrapDegrees(this.getYRot() - this.previousYaw);
		this.previousYaw = this.getYRot();
		this.attitude.tick(this.yawDelta);

		if (!this.level().isClientSide()) {
			this.submergedTicks = this.isEyeInFluid(FluidTags.WATER) ? this.submergedTicks + 1 : 0;
			if (this.submergedTicks >= 60) {
				this.ejectPassengers();
			}
		}
	}

	private void drive() {
		boolean wet = this.isInWater();
		boolean supported = this.clip(new Vec3(0.0, -0.05, 0.0)).y > -0.05 + 1.0E-6;
		boolean climbing = !Double.isNaN(this.climbTarget);
		if (Double.isNaN(this.climbBase) || supported && !climbing) {
			this.climbBase = this.getY();
		}

		// Throttle
		double target = 0.0;
		if (this.input.forward() != this.input.backward()) {
			target = this.input.backward() ? -REVERSE_SPEED : this.input.sprint() ? SPRINT_SPEED : CRUISE_SPEED;
		}
		if (wet) {
			target *= 0.4;
		}
		double rate = target == 0.0 ? COASTING : target * this.speed < 0.0 ? BRAKING : ACCELERATION;
		this.speed += Math.clamp(target - this.speed, -rate, rate);

		this.steer();

		// Vertical velocity
		double vy = this.getDeltaMovement().y;
		if (climbing) {
			vy = Math.min(CLIMB_SPEED, this.climbTarget - this.getY());
		} else if (wet) {
			vy = Math.max(vy * 0.8 - 0.02, -0.1);
		} else if (supported) {
			vy = -0.04;
		} else if (this.hoverTicks > 0) {
			// A moment without gravity at the top of a climb, to get the nose over the edge.
			this.hoverTicks--;
			vy = 0.0;
		} else {
			vy = Math.max((vy - 0.045) * 0.98, -2.0);
		}

		Vec3 forward = Vec3.directionFromRotation(0.0F, this.getYRot());
		Vec3 wanted = new Vec3(forward.x * this.speed, vy, forward.z * this.speed);
		Vec3 allowed = this.clip(wanted);
		boolean blocked = Math.abs(allowed.x - wanted.x) > 1.0E-6 || Math.abs(allowed.z - wanted.z) > 1.0E-6;

		if (blocked && target != 0.0 && (supported || climbing || wet)) {
			double lift = this.findClimbLift(forward.scale(Math.signum(target) * 0.1));
			if (lift > 0.0) {
				this.climbTarget = this.getY() + lift;
				this.speed = Math.copySign(Math.clamp(Math.abs(this.speed), 0.15, CLIMB_SPEED), target);
				if (!climbing) {
					climbing = true;
					vy = Math.min(CLIMB_SPEED, lift);
					wanted = new Vec3(forward.x * this.speed, vy, forward.z * this.speed);
					allowed = this.clip(wanted);
				}
			}
		}
		if (blocked && !climbing && allowed.horizontalDistance() < Math.abs(this.speed) * 0.25) {
			this.speed = 0.0;
		}

		this.setDeltaMovement(wanted.x, vy, wanted.z);
		double targetY = this.climbTarget;
		this.move(MoverType.SELF, allowed);
		boolean landed = allowed.y > wanted.y + 1.0E-6;
		this.setDeltaMovement(wanted.x, landed ? 0.0 : vy, wanted.z);
		this.setOnGround(supported || landed);

		if (climbing) {
			this.resetFallDistance();
			if (this.getY() >= targetY - 1.0E-4) {
				this.climbTarget = Double.NaN;
				this.hoverTicks = 2;
			} else if (allowed.y < wanted.y - 1.0E-6) {
				this.climbTarget = Double.NaN; // hit a ceiling
			}
		}
	}

	private void steer() {
		int turn = (this.input.right() ? 1 : 0) - (this.input.left() ? 1 : 0);
		this.yawVelocity += Math.clamp(turn * TURN_RATE - this.yawVelocity, -TURN_RESPONSE, TURN_RESPONSE);
		if (this.yawVelocity == 0.0F) {
			return;
		}
		float yaw = this.getYRot() + this.yawVelocity;
		// Do not swing the nose or tail into a wall.
		if (this.isFree(this.position(), yaw) || !this.isFree(this.position(), this.getYRot())) {
			this.setYRot(yaw);
		} else {
			this.yawVelocity = 0.0F;
		}
	}

	/** The smallest height to rise by to get past what is ahead, or 0 if it is too tall. */
	private double findClimbLift(Vec3 ahead) {
		double limit = this.climbBase + CLIMB_HEIGHT - this.getY();
		if (limit <= 1.0E-4) {
			return 0.0;
		}
		for (int i = 1; ; i++) {
			double lift = Math.min(i * CLIMB_STEP, limit);
			if (this.clip(new Vec3(0.0, lift, 0.0)).y < lift - 1.0E-6) {
				return 0.0; // something overhead
			}
			if (this.isFree(this.position().add(ahead.x, lift, ahead.z), this.getYRot())) {
				return lift;
			}
			if (lift >= limit) {
				return 0.0;
			}
		}
	}

	private static AABB[] footprint(Vec3 position, float yaw) {
		Vec3 forward = Vec3.directionFromRotation(0.0F, yaw);
		AABB[] boxes = new AABB[3];
		for (int i = 0; i < boxes.length; i++) {
			Vec3 centre = position.add(forward.scale((i - 1) * END_OFFSET));
			boxes[i] = new AABB(
					centre.x - WIDTH / 2, centre.y, centre.z - WIDTH / 2,
					centre.x + WIDTH / 2, centre.y + HEIGHT, centre.z + WIDTH / 2);
		}
		return boxes;
	}

	/** The three collision boxes at the current position. */
	public AABB[] getFootprint() {
		return footprint(this.position(), this.getYRot());
	}

	/** Whether the whole vehicle would fit at the given position and yaw. */
	public boolean isFree(Vec3 position, float yaw) {
		for (AABB box : footprint(position, yaw)) {
			if (!this.level().noCollision(this, box.deflate(1.0E-4))) {
				return false;
			}
		}
		return true;
	}

	/** Shortens a movement so that none of the three boxes runs into anything. */
	private Vec3 clip(Vec3 movement) {
		AABB[] boxes = this.getFootprint();
		AABB around = boxes[0].minmax(boxes[2]).expandTowards(movement);
		List<VoxelShape> entities = this.level().getEntityCollisions(this, around);
		// Twice, as shortening for one box can change the path another one takes.
		for (int pass = 0; pass < 2; pass++) {
			for (AABB box : boxes) {
				movement = Entity.collideBoundingBox(this, movement, box, this.level(), entities);
			}
		}
		return movement;
	}

	/**
	 * Resting on the nose or tail leaves nothing under the hitbox, which the server's
	 * anti-flying check would mistake for hovering and kick the driver.
	 */
	@Override
	public boolean isFlyingVehicle() {
		AABB[] boxes = this.getFootprint();
		return !this.level().noCollision(this, boxes[0].minmax(boxes[2]).inflate(0.5).expandTowards(0.0, -0.6, 0.0));
	}

	@Override
	public boolean causeFallDamage(double fallDistance, float damageModifier, DamageSource source) {
		// Suspension: the drop from a wall it has just climbed must not hurt anyone.
		return super.causeFallDamage(Math.max(0.0, fallDistance - CLIMB_HEIGHT - 1.0), damageModifier, source);
	}

	@Override
	protected double getDefaultGravity() {
		return 0.045;
	}

	@Override
	protected InterpolationHandler createInterpolationHandler() {
		return LinearInterpolationHandler.create(this, 3);
	}

	// ----------------------------------------------------------------- others

	@Override
	public boolean isPickable() {
		return !this.isRemoved();
	}

	@Override
	public boolean canBeCollidedWith(Entity other) {
		return true;
	}

	@Override
	protected MovementEmission getMovementEmission() {
		return MovementEmission.EVENTS;
	}

	@Override
	public void animateHurt(float yaw) {
		this.setHurtDir(-this.getHurtDir());
		this.setHurtTime(10);
		this.setDamage(this.getDamage() * 11.0F);
	}

	@Override
	protected Item getDropItem() {
		return ModContent.DELICA_ITEM;
	}

	@Override
	public ItemStack getPickResult() {
		return new ItemStack(ModContent.DELICA_ITEM);
	}

	@Override
	protected void addAdditionalSaveData(ValueOutput output) {
		for (int seat = 0; seat < SEAT_COUNT; seat++) {
			Entity passenger = this.getPassengerInSeat(seat);
			if (passenger != null) {
				output.store("Seat" + seat, UUIDUtil.CODEC, passenger.getUUID());
			}
		}
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		for (int seat = 0; seat < SEAT_COUNT; seat++) {
			int index = seat;
			input.read("Seat" + seat, UUIDUtil.CODEC).ifPresent(uuid -> this.savedSeats.put(uuid, index));
		}
	}
}
