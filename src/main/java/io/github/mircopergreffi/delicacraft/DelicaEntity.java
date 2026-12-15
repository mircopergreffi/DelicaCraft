package io.github.mircopergreffi.delicacraft;

import com.mojang.serialization.Codec;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.BlockTags;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.Containers;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.HasCustomInventoryScreen;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.InterpolationHandler;
import net.minecraft.world.entity.LinearInterpolationHandler;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.DismountHelper;
import net.minecraft.world.entity.vehicle.VehicleEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.gamerules.GameRules;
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
public class DelicaEntity extends VehicleEntity implements HasCustomInventoryScreen {
	private final Headlights headlights = new Headlights();
	public static final int SEAT_COUNT = 6;
	public static final int DRIVER_SEAT = 0;
	public static final int CARGO_SLOTS = 27;
	/** Fuel is counted in half tanks, so this is ten tanks. */
	public static final int MAX_FUEL = 20;
	/** Share of the normal speed reached on snow without chains. */
	public static final double SNOW_SPEED = 0.6;
	/** Share of the normal speed with any chain fitted on ground that is neither snow nor ice. */
	public static final double CHAINED_SPEED = 0.5;
	/** A hundred hearts. */
	public static final int MAX_WEAR = 200;
	/** Five iron ingots make a wreck as good as new. */
	public static final int REPAIR_PER_INGOT = (MAX_WEAR + 4) / 5;
	/** Hits closer together than this count as one, as for living things. */
	private static final int HIT_COOLDOWN_TICKS = 10;
	/** Clicks on the same wheel closer together than this count as one held button. */
	private static final int CHAIN_REPEAT_TICKS = 6;
	/** Below this speed an unchained Delica on snow counts as stopped. */
	private static final double STUCK_SPEED = 0.05;
	/** Blocks driven on each half tank. */
	public static final double BLOCKS_PER_FUEL = 200.0;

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

	/** Tallest wall the Delica can drive up, in blocks. */
	public static final double CLIMB_HEIGHT = 3.0;
	private static final double CLIMB_STEP = 0.125;
	/** Ticks the Delica stays slow after hauling itself up something tall. */
	private static final int RECOVERY_TICKS = 25;
	private static final double RECOVERY_SPEED = 0.2;

	/**
	 * How hard an obstacle is, by its height: how fast the vehicle rises (blocks per tick), the
	 * most it can drive forward while doing so, and how unevenly the wheels find grip.
	 */
	private enum Obstacle {
		BUMP(1.0, 0.34, DelicaDynamics.MAX_SPEED, 0.0),
		ROCKS(2.0, 0.12, 0.12, 0.35),
		WALL(CLIMB_HEIGHT, 0.08, 0.08, 0.6);

		private final double height;
		private final double rise;
		private final double crawl;
		private final double lurch;

		Obstacle(double height, double rise, double crawl, double lurch) {
			this.height = height;
			this.rise = rise;
			this.crawl = crawl;
			this.lurch = lurch;
		}

		static Obstacle of(double height) {
			return height <= BUMP.height + 0.01 ? BUMP : height <= ROCKS.height + 0.01 ? ROCKS : WALL;
		}
	}

	private static final List<EntityDataAccessor<Integer>> DATA_SEATS = List.of(
			defineSeat(), defineSeat(), defineSeat(), defineSeat(), defineSeat(), defineSeat());

	/** Height of a seated rider's hips above the seat point; riders tip around their hips. */
	private static final Vec3 HIPS = new Vec3(0.0, 0.1, 0.0);

	private static final EntityDataAccessor<Integer> DATA_FUEL =
			SynchedEntityData.defineId(DelicaEntity.class, EntityDataSerializers.INT);

	/** Blocks driven on the current half tank. Server side. */
	private double fuelDistance;
	private Vec3 fuelPosition;
	/** What the driver is doing, for those who are not simulating the driving. */
	private static final EntityDataAccessor<Integer> DATA_STEERING =
			SynchedEntityData.defineId(DelicaEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Boolean> DATA_HANDBRAKE =
			SynchedEntityData.defineId(DelicaEntity.class, EntityDataSerializers.BOOLEAN);

	/** Which wheels carry a snow chain, one bit each: front left, front right, rear left, rear right. */
	private static final EntityDataAccessor<Integer> DATA_CHAINS =
			SynchedEntityData.defineId(DelicaEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> DATA_THROTTLE =
			SynchedEntityData.defineId(DelicaEntity.class, EntityDataSerializers.INT);

	/** Ticks of boost left, and how strong it is: 1 is double speed, 2 is triple. */
	/** Whether the engine is on, and whether the driver holds sprint; for the engine sound. */
	private static final EntityDataAccessor<Boolean> DATA_ENGINE =
			SynchedEntityData.defineId(DelicaEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Boolean> DATA_SPRINT =
			SynchedEntityData.defineId(DelicaEntity.class, EntityDataSerializers.BOOLEAN);
	/** Id of the dye the bodywork is painted with, or -1 for the original white. */
	private static final EntityDataAccessor<Integer> DATA_COLOR =
			SynchedEntityData.defineId(DelicaEntity.class, EntityDataSerializers.INT);
	/** What the number plate says; empty for a blank one. */
	private static final EntityDataAccessor<String> DATA_PLATE =
			SynchedEntityData.defineId(DelicaEntity.class, EntityDataSerializers.STRING);
	private static final EntityDataAccessor<Boolean> DATA_HEADLIGHTS =
			SynchedEntityData.defineId(DelicaEntity.class, EntityDataSerializers.BOOLEAN);
	private static final EntityDataAccessor<Integer> DATA_NOS_TICKS =
			SynchedEntityData.defineId(DelicaEntity.class, EntityDataSerializers.INT);
	private static final EntityDataAccessor<Integer> DATA_NOS_LEVEL =
			SynchedEntityData.defineId(DelicaEntity.class, EntityDataSerializers.INT);

	/** The slot the NOS potion waits in. */
	private final SimpleContainer nos = new SimpleContainer(1) {
		@Override
		public boolean stillValid(Player player) {
			return !DelicaEntity.this.isRemoved() && player.getVehicle() == DelicaEntity.this;
		}
	};
	/** Health the vehicle has lost, in the points that mobs count in (two to a heart). */
	private static final EntityDataAccessor<Integer> DATA_WEAR =
			SynchedEntityData.defineId(DelicaEntity.class, EntityDataSerializers.INT);

	private final DelicaDynamics dynamics = new DelicaDynamics(this);
	private final DelicaAttitude attitude = new DelicaAttitude(this);
	/**
	 * The luggage, shared by everyone aboard. Deliberately not exposed as the entity being a
	 * container, so that hoppers and the like cannot reach it from outside.
	 */
	private final SimpleContainer cargo = new SimpleContainer(CARGO_SLOTS) {
		@Override
		public boolean stillValid(Player player) {
			return !DelicaEntity.this.isRemoved() && player.getVehicle() == DelicaEntity.this;
		}
	};
	private Input input = Input.EMPTY;
	private float yawDelta;
	private float previousYaw = Float.NaN;
	/** Height of the ground the current climb started from. */
	private double climbBase = Double.NaN;
	/** Height being climbed to, or NaN when not climbing. */
	private double climbTarget = Double.NaN;
	private int hoverTicks;
	private int recoveryTicks;
	private int submergedTicks;
	private int requestedSeat = -1;
	private final Map<UUID, Integer> savedSeats = new HashMap<>();
	private final Map<UUID, Integer> leftSeats = new HashMap<>();
	/** Set once the item has been dropped, so that breaking the vehicle cannot yield two. */
	private boolean dropped;
	private int lastChainWheel = -1;
	private int lastChainTick;
	private int lastHitTick = -HIT_COOLDOWN_TICKS;
	private int lastHitWear;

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
		builder.define(DATA_FUEL, 0);
		builder.define(DATA_STEERING, 0);
		builder.define(DATA_HANDBRAKE, false);
		builder.define(DATA_CHAINS, 0);
		builder.define(DATA_THROTTLE, 0);
		builder.define(DATA_ENGINE, false);
		builder.define(DATA_HEADLIGHTS, false);
		builder.define(DATA_COLOR, -1);
		builder.define(DATA_PLATE, "");
		builder.define(DATA_SPRINT, false);
		builder.define(DATA_NOS_TICKS, 0);
		builder.define(DATA_NOS_LEVEL, 0);
		builder.define(DATA_WEAR, 0);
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
		ItemStack held = player.getItemInHand(hand);
		if (held.is(Items.IRON_INGOT)) {
			return this.repair(player, held);
		}
		if (held.is(Items.NAME_TAG)) {
			return this.writePlate(player, held);
		}
		DyeColor dye = held.get(DataComponents.DYE);
		if (dye != null) {
			return this.paint(player, held, dye);
		}
		if (held.isEmpty() || held.is(ModContent.SNOW_CHAIN)) {
			InteractionResult chain = this.useOnWheel(player, held);
			if (chain != InteractionResult.PASS) {
				return chain;
			}
		}
		// A full tank takes no more, and a click with a bucket must not board either. It has to
		// count as used: after a failure the game would try the other hand, which would board.
		if (this.getFuel() >= MAX_FUEL && isBucket(held)) {
			return InteractionResult.CONSUME;
		}
		if (held.getItem() instanceof FuelBucketItem bucket) {
			return this.refuel(player, hand, bucket.getFuel());
		}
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

	// ----------------------------------------------------------------- damage

	public int getWear() {
		return this.entityData.get(DATA_WEAR);
	}

	public void setWear(int wear) {
		this.entityData.set(DATA_WEAR, Math.clamp(wear, 0, MAX_WEAR));
	}

	/** How damaged the vehicle is, from 0 (new) to 1 (wrecked). */
	public float getDamageShare() {
		return (float) this.getWear() / MAX_WEAR;
	}

	/**
	 * Takes a blow as a mob does, losing as much health as the damage dealt. When nothing is left
	 * the vehicle is wrecked.
	 */
	public void takeHit(ServerLevel level, float damage) {
		if (this.isRemoved() || damage <= 0.0F) {
			return;
		}
		int wear = Math.max(1, Math.round(damage));
		int added = wear;
		if (this.tickCount - this.lastHitTick < HIT_COOLDOWN_TICKS) {
			// Only the harder of two near-simultaneous blows counts, such as one explosion
			// reaching the vehicle and everyone inside it.
			added = wear - this.lastHitWear;
			if (added <= 0) {
				return;
			}
		} else {
			this.lastHitTick = this.tickCount;
		}
		this.lastHitWear = wear;

		this.setHurtDir(-this.getHurtDir());
		this.setHurtTime(10);
		this.setDamage(10.0F); // only for the wobble
		level.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.SHIELD_BLOCK, this.getSoundSource(), 0.8F, 0.8F);
		this.setWear(this.getWear() + added);
		if (this.getWear() >= MAX_WEAR) {
			this.wreck(level);
		}
	}

	/** Destroyed for good: everything inside and on it ends up on the ground. */
	private void wreck(ServerLevel level) {
		this.ejectPassengers();
		Containers.dropContents(level, this, this.cargo);
		Containers.dropContents(level, this, this.nos);
		if (this.getChainCount() > 0) {
			Containers.dropItemStack(level, this.getX(), this.getY(), this.getZ(),
					new ItemStack(ModContent.SNOW_CHAIN, this.getChainCount()));
		}
		this.cargo.clearContent();
		this.nos.clearContent();
		this.dropped = true; // there is no vehicle left to pick up
		level.playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.GENERIC_EXPLODE, this.getSoundSource(), 1.0F, 1.2F);
		level.sendParticles(ParticleTypes.EXPLOSION, this.getX(), this.getY() + 1.0, this.getZ(), 6, 1.0, 0.5, 1.0, 0.0);
		this.kill(level);
	}

	/**
	 * A player punching an empty Delica picks it up, as with a boat. Everything else, and any blow
	 * while someone is aboard, damages it.
	 */
	@Override
	public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
		if (this.isRemoved()) {
			return true;
		}
		if (this.isInvulnerableToBase(source) || source.getEntity() != null && this.hasPassenger(source.getEntity())) {
			return false;
		}
		if (source.getDirectEntity() instanceof Player player && (this.getPassengers().isEmpty() || player.getAbilities().instabuild)) {
			return super.hurtServer(level, source, damage);
		}
		this.takeHit(level, damage);
		return true;
	}

	private InteractionResult repair(Player player, ItemStack iron) {
		if (this.getWear() == 0) {
			return InteractionResult.CONSUME; // nothing to mend, and not a reason to get in
		}
		if (!this.level().isClientSide()) {
			this.setWear(this.getWear() - REPAIR_PER_INGOT);
			iron.consume(1, player);
			this.level().playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.IRON_GOLEM_REPAIR,
					this.getSoundSource(), 1.0F, 1.0F);
			player.sendOverlayMessage(Component.translatable("message.delicacraft.condition", this.getConditionPercent()));
		}
		return InteractionResult.SUCCESS;
	}

	public static final int PLATE_LENGTH = 10;

	public String getPlate() {
		return this.entityData.get(DATA_PLATE);
	}

	/** Cleans up what is to be written: capitals only, as on a plate, and not too long to read. */
	public void setPlate(String text) {
		String plate = text.strip().toUpperCase(Locale.ROOT);
		this.entityData.set(DATA_PLATE, plate.length() > PLATE_LENGTH ? plate.substring(0, PLATE_LENGTH) : plate);
	}

	/** A name tag that has been named in an anvil gives the number plate its text. */
	private InteractionResult writePlate(Player player, ItemStack tag) {
		Component name = tag.get(DataComponents.CUSTOM_NAME);
		if (name == null) {
			if (!this.level().isClientSide()) {
				player.sendOverlayMessage(Component.translatable("message.delicacraft.plate_unnamed"));
			}
			return InteractionResult.CONSUME;
		}
		if (!this.level().isClientSide()) {
			this.setPlate(name.getString());
			tag.consume(1, player);
			this.level().playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.ANVIL_USE,
					this.getSoundSource(), 0.4F, 1.4F);
		}
		return InteractionResult.SUCCESS;
	}

	/** The dye the bodywork is painted with, or null for the original white. */
	public DyeColor getColor() {
		return this.entityData.get(DATA_COLOR) < 0 ? null : DyeColor.byId(this.entityData.get(DATA_COLOR));
	}

	public void setColor(DyeColor color) {
		this.entityData.set(DATA_COLOR, color == null || color == DyeColor.WHITE ? -1 : color.getId());
	}

	/** Paints the bodywork with a dye; white takes it back to how it was built. */
	private InteractionResult paint(Player player, ItemStack dye, DyeColor color) {
		DyeColor now = this.getColor();
		if ((now == null ? DyeColor.WHITE : now) == color) {
			return InteractionResult.CONSUME; // already that colour, and not a reason to get in
		}
		if (!this.level().isClientSide()) {
			this.setColor(color);
			dye.consume(1, player);
			this.level().playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.DYE_USE,
					this.getSoundSource(), 1.0F, 1.0F);
		}
		return InteractionResult.SUCCESS;
	}

	/** 100 when sound, 0 when wrecked. */
	public int getConditionPercent() {
		return Mth.ceil(100.0F * (MAX_WEAR - this.getWear()) / MAX_WEAR);
	}

	// -------------------------------------------------------------------- NOS

	public Container getNosSlot() {
		return this.nos;
	}

	public int getNosTicks() {
		return this.entityData.get(DATA_NOS_TICKS);
	}

	/** 0 without boost, 1 for double speed, 2 for triple. */
	public int getNosLevel() {
		return this.getNosTicks() > 0 ? this.entityData.get(DATA_NOS_LEVEL) : 0;
	}

	public void startBoost(int level, int ticks) {
		this.entityData.set(DATA_NOS_LEVEL, level);
		this.entityData.set(DATA_NOS_TICKS, ticks);
	}

	public boolean isHeadlightsOn() {
		return this.entityData.get(DATA_HEADLIGHTS);
	}

	/** The driver switches the headlights. Server side. */
	public void toggleHeadlights(Player player) {
		if (player != this.getControllingPassenger()) {
			return;
		}
		boolean on = !this.isHeadlightsOn();
		this.entityData.set(DATA_HEADLIGHTS, on);
		this.headlights.update(this, on);
		this.level().playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.LEVER_CLICK,
				this.getSoundSource(), 0.6F, on ? 0.8F : 0.6F);
		player.sendOverlayMessage(Component.translatable(on ? "message.delicacraft.headlights_on" : "message.delicacraft.headlights_off"));
	}

	/** Lights that are lit in the world, for tests. */
	public Headlights getHeadlights() {
		return this.headlights;
	}

	/** The driver uses up the potion in the NOS slot. Server side. */
	public void fireNos(Player player) {
		if (player != this.getControllingPassenger() || this.getNosTicks() > 0 || !this.hasPower()) {
			return;
		}
		if (Nos.boostOf(this.nos.getItem(0)) == null) {
			player.sendOverlayMessage(Component.translatable("message.delicacraft.no_nos"));
			return;
		}
		// The boost comes from the potion actually taken out of the slot, in every game mode.
		MobEffectInstance boost = Nos.boostOf(this.nos.removeItem(0, 1));
		if (boost == null || !this.nos.getItem(0).isEmpty()) {
			return;
		}
		this.startBoost(boost.getAmplifier() + 1, boost.getDuration());
		if (!player.hasInfiniteMaterials()) {
			ItemStack bottle = new ItemStack(Items.GLASS_BOTTLE);
			if (!player.getInventory().add(bottle)) {
				this.spawnAtLocation((ServerLevel) this.level(), bottle);
			}
		}
		this.level().playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.FIREWORK_ROCKET_LAUNCH,
				this.getSoundSource(), 2.0F, 0.7F);
	}

	// ------------------------------------------------------------------- snow

	public boolean hasChain(int wheel) {
		return (this.entityData.get(DATA_CHAINS) & 1 << wheel) != 0;
	}

	public void setChain(int wheel, boolean fitted) {
		int chains = this.entityData.get(DATA_CHAINS);
		this.entityData.set(DATA_CHAINS, fitted ? chains | 1 << wheel : chains & ~(1 << wheel));
	}

	public int getChainCount() {
		return Integer.bitCount(this.entityData.get(DATA_CHAINS));
	}

	/** Whether a wheel stands on snow: a layer it has sunk into, or a block it rests on. */
	public boolean isWheelOnSnow(int wheel) {
		Vec3 at = this.wheelPosition(wheel);
		return this.level().getBlockState(BlockPos.containing(at.x, at.y + 0.1, at.z)).is(BlockTags.SNOW)
				|| this.level().getBlockState(BlockPos.containing(at.x, at.y - 0.1, at.z)).is(BlockTags.SNOW);
	}

	/** At least two wheels on snow. */
	public boolean isOnSnow() {
		int wheels = 0;
		for (int wheel = 0; wheel < 4; wheel++) {
			wheels += this.isWheelOnSnow(wheel) ? 1 : 0;
		}
		return wheels >= 2;
	}

	/** At least two wheels on ice of any kind. */
	public boolean isOnIce() {
		int wheels = 0;
		for (int wheel = 0; wheel < 4; wheel++) {
			Vec3 at = this.wheelPosition(wheel);
			wheels += this.level().getBlockState(BlockPos.containing(at.x, at.y - 0.1, at.z)).is(BlockTags.ICE) ? 1 : 0;
		}
		return wheels >= 2;
	}

	/**
	 * Without chains on all four wheels, a Delica that has come to a stop on snow cannot get
	 * going again: the wheels just spin.
	 *
	 * @param speed how fast it is moving over the ground
	 */
	public boolean isStuck(double speed) {
		return speed < STUCK_SPEED && this.getChainCount() < 4 && !this.isInWater() && this.isOnSnow();
	}

	/** -1, 0 or 1: the throttle the driver is holding. */
	public int getThrottle() {
		return this.isLocalInstanceAuthoritative() ? throttleOf(this.input) : this.entityData.get(DATA_THROTTLE);
	}

	/** Whether the driver is holding sprint. */
	public boolean isSprinting() {
		return this.isLocalInstanceAuthoritative() ? this.input.sprint() : this.entityData.get(DATA_SPRINT);
	}

	/** Whether there is a driver and the engine can run. */
	public boolean isEngineRunning() {
		return this.entityData.get(DATA_ENGINE);
	}

	private static int throttleOf(Input input) {
		return (input.forward() ? 1 : 0) - (input.backward() ? 1 : 0);
	}

	private Vec3 wheelPosition(int wheel) {
		double[] offset = DelicaAttitude.WHEELS[wheel];
		return this.position().add(new Vec3(offset[0], 0.0, offset[1]).yRot(-this.getYRot() * Mth.DEG_TO_RAD));
	}

	private int wheelNearest(Entity entity) {
		int nearest = 0;
		for (int wheel = 1; wheel < 4; wheel++) {
			if (entity.position().distanceToSqr(this.wheelPosition(wheel))
					< entity.position().distanceToSqr(this.wheelPosition(nearest))) {
				nearest = wheel;
			}
		}
		return nearest;
	}

	/**
	 * Which wheel the player is looking at, or -1. Worked out from the line of sight, so that it
	 * is exact whichever way the vehicle faces; the collision boxes the crosshair hits are not.
	 */
	private int wheelAimedAt(Player player) {
		float yaw = this.getYRot() * Mth.DEG_TO_RAD;
		Vec3 eye = player.getEyePosition().subtract(this.position()).yRot(yaw);
		Vec3 end = eye.add(player.getViewVector(1.0F).yRot(yaw).scale(6.0));

		int aimed = -1;
		double nearest = Double.MAX_VALUE;
		for (int wheel = 0; wheel < 4; wheel++) {
			double x = DelicaAttitude.WHEELS[wheel][0];
			double z = DelicaAttitude.WHEELS[wheel][1];
			if (eye.x * x < 0.0) {
				continue; // on the other side of the vehicle, out of sight
			}
			AABB box = new AABB(x * 0.7 - 0.35, -0.25, z - 0.5, x * 0.7 + 0.35, 0.95, z + 0.5)
					.move(x * 0.25, 0.0, 0.0);
			double distance = box.clip(eye, end).map(eye::distanceToSqr).orElse(Double.MAX_VALUE);
			if (distance < nearest) {
				aimed = wheel;
				nearest = distance;
			}
		}
		return aimed;
	}

	/**
	 * A click with an empty hand or a chain. On a chained wheel it takes the chain off. With a
	 * chain in hand it otherwise fits it, to the wheel looked at or else the nearest one.
	 *
	 * @return PASS if this click has nothing to do with chains
	 */
	private InteractionResult useOnWheel(Player player, ItemStack held) {
		int wheel = this.wheelAimedAt(player);
		if (wheel < 0 && !held.isEmpty()) {
			wheel = this.wheelNearest(player);
			if (this.hasChain(wheel)) {
				return InteractionResult.CONSUME; // only a click on the wheel itself takes it off
			}
		}
		if (wheel < 0) {
			return InteractionResult.PASS;
		}

		// Holding the button down repeats the click: without this the chain would go on and off,
		// or an emptied wheel would be followed by getting in.
		if (wheel == this.lastChainWheel && this.tickCount - this.lastChainTick < CHAIN_REPEAT_TICKS) {
			this.lastChainTick = this.tickCount;
			return InteractionResult.CONSUME;
		}
		boolean fitted = this.hasChain(wheel);
		if (!fitted && held.isEmpty()) {
			return InteractionResult.PASS;
		}
		if (!this.level().isClientSide()) {
			this.lastChainWheel = wheel;
			this.lastChainTick = this.tickCount;
			this.setChain(wheel, !fitted);
			if (!fitted) {
				held.consume(1, player);
			} else if (!player.hasInfiniteMaterials()) {
				ItemStack chain = new ItemStack(ModContent.SNOW_CHAIN);
				if (!player.getInventory().add(chain)) {
					this.spawnAtLocation((ServerLevel) this.level(), chain); // no room for it
				}
			}
			this.chainSound();
			player.sendOverlayMessage(Component.translatable("message.delicacraft.chains", this.getChainCount()));
		}
		return InteractionResult.SUCCESS;
	}

	private void chainSound() {
		this.level().playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.ARMOR_EQUIP_CHAIN,
				this.getSoundSource(), 1.0F, 0.8F);
	}

	// ------------------------------------------------------------------- fuel

	/** Fuel left, in half tanks. */
	public int getFuel() {
		return this.entityData.get(DATA_FUEL);
	}

	public void setFuel(int fuel) {
		this.entityData.set(DATA_FUEL, Math.clamp(fuel, 0, MAX_FUEL));
	}

	private boolean isDrivenForFree() {
		return this.getControllingPassenger() instanceof Player driver && driver.hasInfiniteMaterials();
	}

	/** Whether the engine can run: there is fuel, or the driver is in creative mode. */
	public boolean hasPower() {
		return this.getFuel() > 0 || this.isDrivenForFree();
	}

	/**
	 * Uses up fuel for the ground covered since the last tick. Measured on the server from where
	 * the vehicle actually is, so it does not matter which side simulates the driving.
	 */
	private void burnFuel() {
		Vec3 position = this.position();
		double driven = this.fuelPosition == null ? 0.0 : position.subtract(this.fuelPosition).horizontalDistance();
		this.fuelPosition = position;

		// Longer jumps are teleports, not driving.
		if (driven > 10.0 || !(this.getControllingPassenger() instanceof Player) || this.isDrivenForFree() || this.getFuel() <= 0) {
			return;
		}
		this.fuelDistance += driven;
		if (this.fuelDistance >= BLOCKS_PER_FUEL - 1.0E-6) {
			this.fuelDistance -= BLOCKS_PER_FUEL;
			this.setFuel(this.getFuel() - 1);
		}
	}

	private static boolean isBucket(ItemStack stack) {
		return stack.is(Items.BUCKET) || stack.getItem() instanceof FuelBucketItem || stack.is(ModContent.CRUDE_OIL_BUCKET);
	}

	/** Pours a fuel bucket in from outside. */
	private InteractionResult refuel(Player player, InteractionHand hand, int amount) {
		if (!this.level().isClientSide()) {
			this.setFuel(this.getFuel() + amount);
			if (!player.hasInfiniteMaterials()) {
				player.setItemInHand(hand, new ItemStack(Items.BUCKET));
			}
			this.level().playSound(null, this.getX(), this.getY(), this.getZ(), SoundEvents.BUCKET_EMPTY, this.getSoundSource(), 1.0F, 1.0F);
		}
		return InteractionResult.SUCCESS;
	}

	// ------------------------------------------------------------------ cargo

	public Container getCargo() {
		return this.cargo;
	}

	/** Reached with the inventory key while aboard. */
	@Override
	public void openCustomInventoryScreen(Player player) {
		if (this.cargo.stillValid(player)) {
			player.openMenu(new SimpleMenuProvider(
					(id, inventory, opener) -> new DelicaMenu(id, inventory, this.cargo, this.nos), this.getDisplayName()));
		}
	}

	/** Whether there is anything the item has to carry, and so must not be lost. */
	private boolean hasSomethingToKeep() {
		return !this.cargo.isEmpty() || !this.nos.isEmpty() || this.getFuel() > 0 || this.fuelDistance > 0.0
				|| this.getChainCount() > 0 || this.getWear() > 0;
	}

	/** The vehicle as an item, with luggage, NOS potion, tank and snow chains. NOS time is not kept. */
	private ItemStack asItem() {
		ItemStack stack = new ItemStack(ModContent.DELICA_ITEM);
		stack.set(DataComponents.CUSTOM_NAME, this.getCustomName());

		List<ItemStack> contents = new ArrayList<>(this.cargo.getItems());
		contents.add(this.nos.getItem(0));
		if (contents.stream().anyMatch(item -> !item.isEmpty())) {
			stack.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(contents));
		}
		if (this.getFuel() > 0 || this.fuelDistance > 0.0 || this.getChainCount() > 0 || this.getWear() > 0 || this.getColor() != null
				|| !this.getPlate().isEmpty()) {
			stack.set(ModContent.STORED_STATE,
					new StoredState(this.getFuel(), this.fuelDistance, this.entityData.get(DATA_CHAINS), this.getWear(),
							this.entityData.get(DATA_COLOR), this.getPlate()));
			List<Component> lore = new ArrayList<>();
			lore.add(Component.translatable("item.delicacraft.delica.fuel", this.getFuel() / 2.0));
			if (!this.getPlate().isEmpty()) {
				lore.add(Component.translatable("message.delicacraft.plate", this.getPlate()));
			}
			if (this.getColor() != null) {
				lore.add(Component.translatable("color.minecraft." + this.getColor().getName()));
			}
			if (this.getChainCount() > 0) {
				lore.add(Component.translatable("message.delicacraft.chains", this.getChainCount()));
			}
			if (this.getWear() > 0) {
				lore.add(Component.translatable("message.delicacraft.condition", this.getConditionPercent()));
			}
			stack.set(DataComponents.LORE, new ItemLore(lore));
		}
		return stack;
	}

	/** Takes back what a broken Delica's item carried. */
	public void restoreFrom(ItemStack stack) {
		this.setCustomName(stack.get(DataComponents.CUSTOM_NAME));
		NonNullList<ItemStack> contents = NonNullList.withSize(CARGO_SLOTS + 1, ItemStack.EMPTY);
		stack.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).copyInto(contents);
		for (int slot = 0; slot < CARGO_SLOTS; slot++) {
			this.cargo.setItem(slot, contents.get(slot));
		}
		this.nos.setItem(0, contents.get(CARGO_SLOTS));

		StoredState state = stack.get(ModContent.STORED_STATE);
		if (state != null) {
			this.setFuel(state.fuel());
			this.fuelDistance = state.distance();
			this.entityData.set(DATA_CHAINS, state.chains() & 15);
			this.setWear(state.wear());
			this.entityData.set(DATA_COLOR, state.color());
			this.entityData.set(DATA_PLATE, state.plate());
		}
	}

	private void dropAsItem(ServerLevel level) {
		this.dropped = true;
		ItemEntity item = this.spawnAtLocation(level, this.asItem());
		if (item != null && this.hasSomethingToKeep()) {
			item.setUnlimitedLifetime(); // too much is in it to let it despawn
		}
	}

	@Override
	protected void destroy(ServerLevel level, DamageSource source) {
		if (this.hasSomethingToKeep() || level.getGameRules().get(GameRules.ENTITY_DROPS)) {
			this.dropAsItem(level);
		}
		this.kill(level);
	}

	@Override
	public void remove(RemovalReason reason) {
		if (this.level() instanceof ServerLevel level && reason.shouldDestroy() && !this.isRemoved()) {
			// Removed some other way, such as a creative punch or /kill: still keep what is inside.
			if (!this.dropped && this.hasSomethingToKeep()) {
				this.dropAsItem(level);
			}
		}
		if (reason.shouldDestroy()) {
			this.headlights.clear(this);
		}
		super.remove(reason);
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
		return this.dynamics.forwardSpeed();
	}

	/**
	 * Angle of the front wheels, positive to the left, in radians.
	 *
	 * @param speed how fast the vehicle is seen to be going, used where the driving is not simulated
	 */
	public double getSteerAngle(double speed) {
		if (this.isLocalInstanceAuthoritative()) {
			return this.dynamics.steerAngle();
		}
		return this.entityData.get(DATA_STEERING) * DelicaDynamics.steeringLock(speed);
	}

	public boolean isHandbrakeOn() {
		return this.isLocalInstanceAuthoritative() ? this.input.jump() : this.entityData.get(DATA_HANDBRAKE);
	}

	/** -1, 0 or 1 from the driver's keys; positive is left. */
	private static int steeringOf(Input input) {
		return (input.left() ? 1 : 0) - (input.right() ? 1 : 0);
	}

	/** Tells everyone else what the driver is doing; the server hears it from the driver's client. */
	private void shareControls() {
		Input keys = this.getControllingPassenger() instanceof ServerPlayer driver ? driver.getLastClientInput()
				: this.getControllingPassenger() == null ? this.input : Input.EMPTY;
		this.entityData.set(DATA_STEERING, steeringOf(keys));
		this.entityData.set(DATA_HANDBRAKE, keys.jump());
		this.entityData.set(DATA_THROTTLE, throttleOf(keys));
		this.entityData.set(DATA_SPRINT, keys.sprint());
		this.entityData.set(DATA_ENGINE, this.getControllingPassenger() instanceof Player && this.hasPower());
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
			this.dynamics.stop();
			this.climbBase = Double.NaN;
			this.climbTarget = Double.NaN;
			this.setDeltaMovement(Vec3.ZERO);
		}

		this.applyEffectsFromBlocks();

		this.yawDelta = Float.isNaN(this.previousYaw) ? 0.0F : Mth.wrapDegrees(this.getYRot() - this.previousYaw);
		this.previousYaw = this.getYRot();
		this.attitude.tick(this.yawDelta);

		if (!this.level().isClientSide()) {
			if (this.getNosTicks() > 0) {
				this.entityData.set(DATA_NOS_TICKS, this.getNosTicks() - 1);
			}
			this.shareControls();
			if (this.tickCount % 2 == 0) {
				this.headlights.update(this, this.isHeadlightsOn());
			}
			this.burnFuel();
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

		// Throttle; with an empty tank the vehicle only rolls to a halt.
		double target = 0.0;
		if (this.hasPower() && this.input.forward() != this.input.backward()) {
			target = this.input.backward() ? -REVERSE_SPEED : this.input.sprint() ? SPRINT_SPEED : CRUISE_SPEED;
		}
		if (wet) {
			target *= 0.4;
		}
		if (!climbing && this.isStuck(this.dynamics.velocity().horizontalDistance())) {
			target = 0.0; // nothing to push against
		} else if (this.isOnSnow()) {
			target *= this.getChainCount() < 4 ? SNOW_SPEED : 1.0;
		} else if (this.getChainCount() > 0 && !this.isOnIce()) {
			target *= CHAINED_SPEED; // chains are for snow and ice; anywhere else they hold you back
		}
		int boost = this.getNosLevel();
		target *= 1 + boost;
		if (climbing && target == 0.0) {
			// Lifting off the throttle half way up loses grip and the vehicle slides back.
			this.climbTarget = Double.NaN;
			climbing = false;
		}
		if (this.recoveryTicks > 0 && !climbing) {
			this.recoveryTicks--;
			target = Math.clamp(target, -RECOVERY_SPEED, RECOVERY_SPEED);
		}
		// Climbing, floating and the moment at the top of a climb all count as having grip.
		boolean grounded = supported || climbing || wet || this.hoverTicks > 0;
		float turn = this.dynamics.tick(target, steeringOf(this.input), this.input.jump(), grounded, 1 + boost);
		if (turn != 0.0F) {
			float yaw = this.getYRot() + turn;
			// Do not swing the nose or tail into a wall.
			if (this.isFree(this.position(), yaw) || !this.isFree(this.position(), this.getYRot())) {
				this.setYRot(yaw);
			} else {
				this.dynamics.stopTurning();
			}
		}

		// Vertical velocity
		double vy = this.getDeltaMovement().y;
		if (climbing) {
			vy = this.climbRate(this.climbTarget);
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
		Vec3 velocity = this.dynamics.velocity();
		Vec3 wanted = new Vec3(velocity.x, vy, velocity.z);
		Vec3 allowed = this.clip(wanted);
		boolean blocked = Math.abs(allowed.x - wanted.x) > 1.0E-6 || Math.abs(allowed.z - wanted.z) > 1.0E-6;

		// Look just past where the nose would come to a halt: any nearer and it would seem that
		// there is nothing to climb, much further and it could see beyond a thin wall.
		double contact = Math.max(0.0, allowed.dot(forward) * Math.signum(target));
		Vec3 ahead = forward.scale(Math.signum(target) * (contact + 0.1));
		// Only what is in the way of driving is climbed, not what the vehicle slides into sideways.
		if (blocked && target != 0.0 && (supported || climbing || wet)
				&& !this.isFree(this.position().add(ahead), this.getYRot())) {
			double lift = this.findClimbLift(ahead);
			if (lift > 0.0) {
				this.climbTarget = this.getY() + lift;
				Obstacle obstacle = Obstacle.of(this.climbTarget - this.climbBase);
				this.dynamics.crawl(target, 0.08, obstacle.crawl);
				if (obstacle != Obstacle.BUMP) {
					this.recoveryTicks = RECOVERY_TICKS;
				}
				if (!climbing) {
					climbing = true;
					vy = this.climbRate(this.climbTarget);
					wanted = new Vec3(this.dynamics.velocity().x, vy, this.dynamics.velocity().z);
					allowed = this.clip(wanted);
				}
			}
		}
		if (blocked && !climbing) {
			this.dynamics.collide(wanted, allowed);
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

	/** Vertical speed while climbing towards a height. */
	private double climbRate(double target) {
		Obstacle obstacle = Obstacle.of(target - this.climbBase);
		double rate = obstacle.rise * (1.0 + obstacle.lurch * Math.sin(this.tickCount * 0.9));
		return Math.min(rate, target - this.getY());
	}

	/** The smallest height to rise by to get past what is ahead, or 0 if it is too tall. */
	private double findClimbLift(Vec3 ahead) {
		double height = this.getY() - this.climbBase;
		if (height >= CLIMB_HEIGHT - 1.0E-4) {
			return 0.0;
		}
		// Heights are tried in whole steps above the ground the climb started from, so that the
		// result tells exactly how tall the obstacle is.
		for (int i = (int) Math.floor(height / CLIMB_STEP + 1.0E-4) + 1; ; i++) {
			double total = Math.min(i * CLIMB_STEP, CLIMB_HEIGHT);
			double lift = total - height;
			if (this.clip(new Vec3(0.0, lift, 0.0)).y < lift - 1.0E-6) {
				return 0.0; // something overhead
			}
			if (this.isFree(this.position().add(ahead.x, lift, ahead.z), this.getYRot())) {
				return lift;
			}
			if (total >= CLIMB_HEIGHT) {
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
		// Height first, for all boxes together: resting on the nose alone, the others must not
		// sink below the ledge and then snag on it when moving forward.
		double y = movement.y;
		for (AABB box : boxes) {
			y = Entity.collideBoundingBox(this, new Vec3(0.0, y, 0.0), box, this.level(), entities).y;
		}
		Vec3 along = new Vec3(movement.x, 0.0, movement.z);
		// Twice, as shortening for one box can change the path another one takes.
		for (int pass = 0; pass < 2; pass++) {
			for (AABB box : boxes) {
				along = Entity.collideBoundingBox(this, along, box.move(0.0, y, 0.0), this.level(), entities);
			}
		}
		movement = new Vec3(along.x, y, along.z);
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
		ContainerHelper.saveAllItems(output, this.cargo.getItems());
		output.putInt("Fuel", this.getFuel());
		output.store("Nos", ItemStack.OPTIONAL_CODEC, this.nos.getItem(0));
		output.putInt("NosTicks", this.getNosTicks());
		output.putInt("NosLevel", this.getNosLevel());
		output.putInt("Wear", this.getWear());
		output.putBoolean("Headlights", this.isHeadlightsOn());
		output.putInt("Color", this.entityData.get(DATA_COLOR));
		output.putString("Plate", this.getPlate());
		output.store("LightBlocks", Codec.LONG.listOf(), this.headlights.save());
		output.putInt("Chains", this.entityData.get(DATA_CHAINS));
		output.putDouble("FuelDistance", this.fuelDistance);
		for (int seat = 0; seat < SEAT_COUNT; seat++) {
			Entity passenger = this.getPassengerInSeat(seat);
			if (passenger != null) {
				output.store("Seat" + seat, UUIDUtil.CODEC, passenger.getUUID());
			}
		}
	}

	@Override
	protected void readAdditionalSaveData(ValueInput input) {
		this.cargo.clearContent();
		ContainerHelper.loadAllItems(input, this.cargo.getItems());
		this.setFuel(input.getIntOr("Fuel", 0));
		this.nos.setItem(0, input.read("Nos", ItemStack.OPTIONAL_CODEC).orElse(ItemStack.EMPTY));
		this.startBoost(input.getIntOr("NosLevel", 0), input.getIntOr("NosTicks", 0));
		this.setWear(input.getIntOr("Wear", 0));
		this.entityData.set(DATA_HEADLIGHTS, input.getBooleanOr("Headlights", false));
		this.entityData.set(DATA_COLOR, input.getIntOr("Color", -1));
		this.setPlate(input.getStringOr("Plate", ""));
		input.read("LightBlocks", Codec.LONG.listOf()).ifPresent(this.headlights::load);
		this.entityData.set(DATA_CHAINS, input.getIntOr("Chains", 0) & 15);
		this.fuelDistance = input.getDoubleOr("FuelDistance", 0.0);
		for (int seat = 0; seat < SEAT_COUNT; seat++) {
			int index = seat;
			input.read("Seat" + seat, UUIDUtil.CODEC).ifPresent(uuid -> this.savedSeats.put(uuid, index));
		}
	}
}
