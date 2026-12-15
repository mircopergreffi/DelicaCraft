package io.github.mircopergreffi.delicacraft.test;

import java.util.Arrays;

import io.github.mircopergreffi.delicacraft.DelicaAttitude;
import io.github.mircopergreffi.delicacraft.DelicaCraft;
import io.github.mircopergreffi.delicacraft.DelicaEntity;
import io.github.mircopergreffi.delicacraft.DelicaGearbox;
import io.github.mircopergreffi.delicacraft.DelicaMenu;
import io.github.mircopergreffi.delicacraft.Nos;
import io.github.mircopergreffi.delicacraft.StoredState;
import io.github.mircopergreffi.delicacraft.ModContent;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.entity.player.Player;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import net.minecraft.world.level.block.entity.BrewingStandBlockEntity;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlastFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.FurnaceBlockEntity;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

public class DelicaGameTests {
	private static final String ARENA = "delicacraft-test:arena";
	private static final Input FORWARD = new Input(true, false, false, false, false, false, false);
	private static final Input SPRINT = new Input(true, false, false, false, false, false, true);

	@GameTest(structure = ARENA, maxTicks = 100)
	public void cruisesAtTenMetresPerSecond(GameTestHelper helper) {
		checkTopSpeed(helper, FORWARD, DelicaEntity.CRUISE_SPEED);
	}

	@GameTest(structure = ARENA, maxTicks = 100)
	public void sprintsAtTwentyMetresPerSecond(GameTestHelper helper) {
		checkTopSpeed(helper, SPRINT, DelicaEntity.SPRINT_SPEED);
	}

	private void checkTopSpeed(GameTestHelper helper, Input input, double expected) {
		DelicaEntity delica = place(helper);
		delica.setInput(input);
		helper.runAfterDelay(28, () -> {
			Vec3 before = delica.position();
			helper.runAfterDelay(4, () -> {
				double perTick = delica.position().subtract(before).horizontalDistance() / 4;
				helper.assertTrue(Math.abs(perTick - expected) < 0.01, "speed was " + perTick);
				helper.succeed();
			});
		});
	}

	@GameTest(structure = ARENA, maxTicks = 170)
	public void climbsOverThreeHighWall(GameTestHelper helper) {
		wall(helper, 14, 3, 1);
		DelicaEntity delica = place(helper);
		delica.setInput(FORWARD);
		helper.succeedWhen(() -> {
			Vec3 at = helper.relativeVec(delica.position());
			helper.assertTrue(at.z > 20 && at.y < 1.01, "stuck at " + at);
		});
	}

	@GameTest(structure = ARENA, maxTicks = 170)
	public void climbsOntoThreeHighLedge(GameTestHelper helper) {
		wall(helper, 14, 3, 30);
		DelicaEntity delica = place(helper);
		delica.setInput(FORWARD);
		helper.succeedWhen(() -> {
			Vec3 at = helper.relativeVec(delica.position());
			helper.assertTrue(at.z > 20 && Math.abs(at.y - 4) < 0.01, "not on top: " + at);
		});
	}

	@GameTest(structure = ARENA, maxTicks = 100)
	public void isStoppedByFourHighWall(GameTestHelper helper) {
		wall(helper, 14, 4, 1);
		DelicaEntity delica = place(helper);
		delica.setInput(SPRINT);
		helper.runAfterDelay(80, () -> {
			Vec3 at = helper.relativeVec(delica.position());
			// The nose reaches 2.25 blocks ahead of the centre.
			helper.assertTrue(at.z <= 14 - 2.25 + 0.01 && at.y < 1.01, "got to " + at);
			helper.succeed();
		});
	}

	@GameTest(structure = ARENA, maxTicks = 170)
	public void climbsThreeHighWallAtThirtyDegrees(GameTestHelper helper) {
		climbAtAnAngle(helper, 30.0F);
	}

	@GameTest(structure = ARENA, maxTicks = 170)
	public void climbsThreeHighWallAtFortyFiveDegrees(GameTestHelper helper) {
		climbAtAnAngle(helper, 45.0F);
	}

	private void climbAtAnAngle(GameTestHelper helper, float yaw) {
		wall(helper, 14, 3, 1);
		DelicaEntity delica = place(helper, new Vec3(27.0, 1.0, 5.0));
		delica.setYRot(yaw);
		delica.setInput(FORWARD);
		helper.succeedWhen(() -> {
			Vec3 at = helper.relativeVec(delica.position());
			helper.assertTrue(at.z > 18 && at.y < 1.01, "stuck at " + at);
			delica.setInput(Input.EMPTY);
		});
	}

	@GameTest(structure = ARENA, maxTicks = 100)
	public void passengersKeepTheirSeats(GameTestHelper helper) {
		DelicaEntity delica = place(helper);
		Player[] players = new Player[DelicaEntity.SEAT_COUNT];
		for (int i = 0; i < players.length; i++) {
			players[i] = helper.makeMockPlayer(GameType.SURVIVAL);
			players[i].setPos(delica.position());
			helper.assertTrue(players[i].startRiding(delica), "player " + i + " could not board");
		}
		Player extra = helper.makeMockPlayer(GameType.SURVIVAL);
		helper.assertTrue(!extra.startRiding(delica), "a seventh player boarded");

		int[] seats = new int[players.length];
		for (int i = 0; i < players.length; i++) {
			seats[i] = delica.getSeatOf(players[i]);
		}
		Player driver = (Player) delica.getControllingPassenger();
		driver.stopRiding();

		helper.assertTrue(delica.getControllingPassenger() == null, "someone else took the wheel");
		for (int i = 0; i < players.length; i++) {
			if (players[i] != driver) {
				helper.assertTrue(delica.getSeatOf(players[i]) == seats[i], "player " + i + " changed seat");
			}
		}
		helper.succeed();
	}

	/** A player boarding from the left rear door gets the left rear seat. */
	@GameTest(structure = ARENA, maxTicks = 100)
	public void seatDependsOnWhereYouBoard(GameTestHelper helper) {
		DelicaEntity delica = place(helper);
		Player player = helper.makeMockPlayer(GameType.SURVIVAL);
		player.setPos(delica.position().add(2.0, 0.0, -1.5)); // yaw 0: +x is left, -z is behind
		int seat = delica.findSeatFor(player);
		helper.assertTrue(seat == 5, "got seat " + seat);
		helper.succeed();
	}

	@GameTest(structure = ARENA, maxTicks = 150)
	public void pitchesUpWhileClimbingThenLevels(GameTestHelper helper) {
		wall(helper, 14, 3, 30);
		DelicaEntity delica = place(helper);
		delica.setInput(FORWARD);
		float[] steepest = {0.0F};
		helper.onEachTick(() -> steepest[0] = Math.max(steepest[0], delica.getAttitude().chassisPitch(1.0F)));
		helper.runAfterDelay(90, () -> delica.setInput(Input.EMPTY));
		helper.runAfterDelay(140, () -> {
			helper.assertTrue(steepest[0] > 20, "only pitched up " + steepest[0]);
			float pitch = delica.getAttitude().bodyPitch(1.0F);
			helper.assertTrue(Math.abs(pitch) < 2, "did not level out: " + pitch);
			helper.succeed();
		});
	}

	@GameTest(structure = ARENA, maxTicks = 150)
	public void noseDipsDrivingOffALedge(GameTestHelper helper) {
		for (int z = 0; z < 12; z++) {
			wall(helper, z, 3, 1);
		}
		DelicaEntity delica = place(helper, new Vec3(8.0, 4.0, 6.0));
		delica.setInput(FORWARD);
		float[] lowest = {0.0F};
		helper.onEachTick(() -> lowest[0] = Math.min(lowest[0], delica.getAttitude().chassisPitch(1.0F)));
		helper.runAfterDelay(45, () -> delica.setInput(Input.EMPTY));
		helper.runAfterDelay(100, () -> {
			helper.assertTrue(lowest[0] < -10, "nose only dipped to " + lowest[0]);
			float pitch = delica.getAttitude().bodyPitch(1.0F);
			helper.assertTrue(Math.abs(pitch) < 2, "did not level out: " + pitch);
			helper.succeed();
		});
	}

	@GameTest(structure = ARENA, maxTicks = 100)
	public void rollsOutOfTheCorner(GameTestHelper helper) {
		DelicaEntity delica = place(helper, new Vec3(20.0, 1.0, 8.0));
		delica.setInput(FORWARD);
		helper.runAfterDelay(20, () -> delica.setInput(new Input(true, false, false, true, false, false, false)));
		helper.runAfterDelay(35, () -> {
			// Turning right leans the body to the left, i.e. negative roll.
			float roll = delica.getAttitude().bodyRoll(1.0F);
			helper.assertTrue(roll < -2, "roll was " + roll);
			helper.assertTrue(Math.abs(delica.getAttitude().chassisRoll(1.0F)) < 0.5, "wheels left the ground");
			helper.succeed();
		});
	}

	@GameTest(structure = ARENA, maxTicks = 100)
	public void oneBlockIsOnlyABump(GameTestHelper helper) {
		checkClimbDuration(helper, 1, 1, 4);
	}

	@GameTest(structure = ARENA)
	public void oneBlockDoesNotStopIt(GameTestHelper helper) {
		wall(helper, 14, 1, 30);
		DelicaEntity delica = place(helper);
		delica.setInput(FORWARD);
		double[] slowest = {Double.MAX_VALUE};
		helper.onEachTick(() -> {
			if (delica.tickCount > 14) { // up to speed before the step
				slowest[0] = Math.min(slowest[0], delica.getSpeed());
			}
		});
		helper.runAfterDelay(19, () -> {
			helper.assertTrue(slowest[0] > 0.45, "slowed to " + slowest[0]);
			helper.succeed();
		});
	}

	@GameTest(structure = ARENA, maxTicks = 100)
	public void twoBlocksAreACrawl(GameTestHelper helper) {
		checkClimbDuration(helper, 2, 12, 28);
	}

	@GameTest(structure = ARENA, maxTicks = 130)
	public void threeBlocksAreASlowerCrawl(GameTestHelper helper) {
		checkClimbDuration(helper, 3, 28, 55);
	}

	/** Counts the ticks spent rising on to a ledge. */
	private void checkClimbDuration(GameTestHelper helper, int height, int fewest, int most) {
		wall(helper, 14, height, 30);
		DelicaEntity delica = place(helper);
		delica.setInput(FORWARD);
		int[] rising = {0};
		double[] last = {delica.getY()};
		helper.onEachTick(() -> {
			if (delica.getY() > last[0] + 0.01) {
				rising[0]++;
			}
			last[0] = delica.getY();
		});
		helper.succeedWhen(() -> {
			Vec3 at = helper.relativeVec(delica.position());
			helper.assertTrue(at.z > 20 && Math.abs(at.y - 1 - height) < 0.01, "not on top: " + at);
			helper.assertTrue(rising[0] >= fewest && rising[0] <= most, "rose for " + rising[0] + " ticks");
			delica.setInput(Input.EMPTY);
		});
	}

	@GameTest(structure = ARENA)
	public void wheelsTurnAtGroundSpeed(GameTestHelper helper) {
		DelicaEntity delica = place(helper);
		delica.setInput(FORWARD);
		helper.runAfterDelay(15, () -> {
			// The wheels wrap around, so compare within one turn.
			double turned = delica.getAttitude().spin(0, 1.0F) - delica.getAttitude().spin(0, 0.0F);
			double expected = DelicaEntity.CRUISE_SPEED / DelicaAttitude.WHEEL_RADIUS;
			helper.assertTrue(Math.abs(turned - expected) < 0.01, "turned " + turned + " instead of " + expected);
			helper.succeed();
		});
	}

	@GameTest(structure = ARENA)
	public void cargoIsOnlyOpenToThoseAboard(GameTestHelper helper) {
		DelicaEntity delica = place(helper);
		Player player = helper.makeMockPlayer(GameType.SURVIVAL);
		player.setPos(delica.position());
		helper.assertTrue(!delica.getCargo().stillValid(player), "open from outside");
		helper.assertTrue(player.startRiding(delica), "could not board");
		helper.assertTrue(delica.getCargo().stillValid(player), "not open from inside");
		player.stopRiding();
		helper.assertTrue(!delica.getCargo().stillValid(player), "still open after getting out");
		helper.succeed();
	}

	@GameTest(structure = ARENA)
	public void cargoIsSavedWithTheVehicle(GameTestHelper helper) {
		DelicaEntity delica = place(helper);
		delica.getCargo().setItem(26, new ItemStack(Items.DIAMOND, 7));
		delica.setFuel(13);

		TagValueOutput output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, helper.getLevel().registryAccess());
		delica.saveWithoutId(output);
		DelicaEntity copy = place(helper, new Vec3(8.0, 1.0, 20.0));
		copy.load(TagValueInput.create(ProblemReporter.DISCARDING, helper.getLevel().registryAccess(), output.buildResult()));

		ItemStack loaded = copy.getCargo().getItem(26);
		helper.assertTrue(loaded.is(Items.DIAMOND) && loaded.getCount() == 7, "loaded " + loaded);
		helper.assertTrue(copy.getFuel() == 13, "loaded fuel " + copy.getFuel());
		copy.discard();
		helper.succeed();
	}

	@GameTest(structure = ARENA)
	public void aBrokenVehicleKeepsItsContents(GameTestHelper helper) {
		DelicaEntity delica = place(helper);
		delica.getCargo().setItem(5, new ItemStack(Items.DIAMOND, 3));
		delica.getNosSlot().setItem(0, PotionContents.createItemStack(Items.POTION, Nos.POTION));
		delica.setFuel(7);
		delica.setChain(1, true);
		delica.setChain(2, true);
		delica.setWear(100);
		delica.setColor(DyeColor.BLUE);
		delica.setPlate("DELI 4WD");
		delica.startBoost(1, 300);

		// Enough punches to break it.
		Player puncher = helper.makeMockPlayer(GameType.SURVIVAL);
		delica.hurtServer(helper.getLevel(), helper.getLevel().damageSources().playerAttack(puncher), 100.0F);
		helper.assertTrue(delica.isRemoved(), "not broken");
		checkRebuilt(helper, delica);
	}

	@GameTest(structure = ARENA)
	public void aCreativePunchKeepsTheContentsToo(GameTestHelper helper) {
		DelicaEntity delica = place(helper);
		delica.getCargo().setItem(5, new ItemStack(Items.DIAMOND, 3));
		delica.getNosSlot().setItem(0, PotionContents.createItemStack(Items.POTION, Nos.POTION));
		delica.setFuel(7);
		delica.setChain(1, true);
		delica.setChain(2, true);
		delica.setWear(100);
		delica.setColor(DyeColor.BLUE);
		delica.setPlate("DELI 4WD");

		Player player = helper.makeMockPlayer(GameType.CREATIVE);
		player.getAbilities().instabuild = true;
		delica.hurtServer(helper.getLevel(), helper.getLevel().damageSources().playerAttack(player), 1.0F);
		helper.assertTrue(delica.isRemoved(), "not broken");
		checkRebuilt(helper, delica);
	}

	/** Finds the single dropped item, places its contents in a new vehicle and compares. */
	private static void checkRebuilt(GameTestHelper helper, DelicaEntity broken) {
		var items = helper.getLevel().getEntitiesOfClass(ItemEntity.class, broken.getBoundingBox().inflate(4.0));
		helper.assertTrue(items.size() == 1 && items.get(0).getItem().is(ModContent.DELICA_ITEM), "dropped " + items);

		DelicaEntity rebuilt = place(helper, new Vec3(8.0, 1.0, 20.0));
		rebuilt.setFuel(0);
		rebuilt.restoreFrom(items.get(0).getItem());
		ItemStack luggage = rebuilt.getCargo().getItem(5);
		helper.assertTrue(luggage.is(Items.DIAMOND) && luggage.getCount() == 3, "luggage " + luggage);
		helper.assertTrue(Nos.boostOf(rebuilt.getNosSlot().getItem(0)) != null, "NOS potion lost");
		helper.assertTrue(rebuilt.getFuel() == 7, "fuel " + rebuilt.getFuel());
		helper.assertTrue(rebuilt.getNosTicks() == 0, "NOS time was kept");
		helper.assertTrue(!rebuilt.hasChain(0) && rebuilt.hasChain(1) && rebuilt.hasChain(2) && !rebuilt.hasChain(3),
				"chains not kept on their wheels");
		helper.assertTrue(rebuilt.getWear() == 100, "picking it up repaired it: " + rebuilt.getWear());
		helper.assertTrue(rebuilt.getColor() == DyeColor.BLUE, "colour " + rebuilt.getColor());
		helper.assertTrue(rebuilt.getPlate().equals("DELI 4WD"), "plate " + rebuilt.getPlate());
		rebuilt.setColor(null);
		rebuilt.setPlate("");
		items.get(0).discard();
		rebuilt.getCargo().clearContent();
		rebuilt.getNosSlot().clearContent();
		rebuilt.setFuel(0);
		rebuilt.setWear(0);
		for (int wheel = 0; wheel < 4; wheel++) {
			rebuilt.setChain(wheel, false);
		}
		rebuilt.discard();
		helper.succeed();
	}

	/** The distance already driven on the half tank in use survives breaking and placing. */
	@GameTest(structure = ARENA, maxTicks = 100)
	public void aBrokenVehicleRemembersItsDistance(GameTestHelper helper) {
		DelicaEntity delica = place(helper);
		ItemStack item = new ItemStack(ModContent.DELICA_ITEM);
		item.set(ModContent.STORED_STATE, new StoredState(10, 190.0, 0, 0, -1, ""));
		delica.restoreFrom(item);

		Player driver = helper.makeMockPlayer(GameType.SURVIVAL);
		driver.setPos(delica.position().add(-2.0, 0.0, 0.7));
		helper.assertTrue(driver.startRiding(delica), "could not board");
		Vec3 start = delica.position();
		helper.runAfterDelay(5, () -> delica.setPos(start.add(0.0, 0.0, 6.0)));
		helper.runAfterDelay(10, () -> delica.setPos(start.add(0.0, 0.0, 12.0)));
		helper.runAfterDelay(20, () -> {
			helper.assertTrue(delica.getFuel() == 9, "fuel " + delica.getFuel());
			helper.succeed();
		});
	}

	@GameTest(structure = ARENA)
	public void luggageCannotHoldItemsThatCarryLuggage(GameTestHelper helper) {
		DelicaEntity delica = place(helper);
		Player player = helper.makeMockPlayer(GameType.SURVIVAL);
		DelicaMenu menu = new DelicaMenu(1, player.getInventory(), delica.getCargo(), delica.getNosSlot());
		helper.assertTrue(!menu.getSlot(0).mayPlace(new ItemStack(ModContent.DELICA_ITEM)), "took a Delica");
		helper.assertTrue(!menu.getSlot(0).mayPlace(new ItemStack(Blocks.SHULKER_BOX)), "took a shulker box");
		helper.assertTrue(menu.getSlot(0).mayPlace(new ItemStack(Items.DIAMOND)), "refused a diamond");
		helper.succeed();
	}

	@GameTest(structure = ARENA)
	public void emptyTankStopsTheEngine(GameTestHelper helper) {
		DelicaEntity delica = place(helper);
		delica.setFuel(0);
		delica.setInput(new Input(true, false, false, true, false, false, false));
		Vec3 start = delica.position();
		helper.runAfterDelay(15, () -> {
			helper.assertTrue(delica.position().distanceTo(start) < 0.01 && delica.getYRot() == 0.0F,
					"moved to " + delica.position() + " yaw " + delica.getYRot());
			helper.succeed();
		});
	}

	@GameTest(structure = ARENA)
	public void fuelBucketsFillTheTank(GameTestHelper helper) {
		DelicaEntity delica = place(helper);
		delica.setFuel(0);
		Player player = helper.makeMockPlayer(GameType.SURVIVAL);

		pour(helper, delica, player, ModContent.BIOFUEL_BUCKET, 1);
		pour(helper, delica, player, ModContent.GASOLINE_BUCKET, 5);
		delica.setFuel(19);
		pour(helper, delica, player, ModContent.GASOLINE_BUCKET, DelicaEntity.MAX_FUEL);
		helper.assertTrue(!player.isPassenger(), "refuelling boarded the vehicle");

		// A full tank takes no bucket, and uses up the click so that nothing else boards the player.
		for (Item bucket : new Item[] {ModContent.BIOFUEL_BUCKET, ModContent.GASOLINE_BUCKET, ModContent.CRUDE_OIL_BUCKET, Items.BUCKET}) {
			player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(bucket));
			var result = delica.interact(player, InteractionHand.MAIN_HAND, Vec3.ZERO);
			helper.assertTrue(result == InteractionResult.CONSUME, bucket + " left the click unused: " + result);
			helper.assertTrue(player.getMainHandItem().is(bucket) && !player.isPassenger(), "full tank took " + bucket);
		}
		helper.succeed();
	}

	private static void pour(GameTestHelper helper, DelicaEntity delica, Player player, Item bucket, int expected) {
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(bucket));
		delica.interact(player, InteractionHand.MAIN_HAND, Vec3.ZERO);
		helper.assertTrue(delica.getFuel() == expected, "fuel is " + delica.getFuel() + " instead of " + expected);
		helper.assertTrue(player.getMainHandItem().is(Items.BUCKET), "no empty bucket back");
	}

	/** Moving the vehicle by hand stands in for a driver's client doing so. */
	@GameTest(structure = ARENA, maxTicks = 100)
	public void burnsHalfATankEveryTwoHundredBlocks(GameTestHelper helper) {
		DelicaEntity delica = place(helper);
		Player driver = helper.makeMockPlayer(GameType.SURVIVAL);
		driver.setPos(delica.position().add(-2.0, 0.0, 0.7)); // at the front right door
		helper.assertTrue(driver.startRiding(delica), "could not board");
		helper.assertTrue(delica.getControllingPassenger() == driver, "not in the driver's seat");
		Vec3 start = delica.position();
		int[] ticks = {0};
		helper.onEachTick(() -> {
			if (ticks[0] < 50) {
				// 5 blocks to and fro each tick
				delica.setPos(start.x, start.y, start.z + (++ticks[0] % 2) * 5.0);
			}
		});
		helper.runAfterDelay(30, () -> helper.assertTrue(delica.getFuel() == DelicaEntity.MAX_FUEL, "burnt fuel early"));
		helper.runAfterDelay(60, () -> {
			helper.assertTrue(delica.getFuel() == DelicaEntity.MAX_FUEL - 1, "fuel is " + delica.getFuel());
			helper.succeed();
		});
	}

	@GameTest(structure = ARENA)
	public void fuelRecipesExist(GameTestHelper helper) {
		var recipes = helper.getLevel().recipeAccess();
		for (String name : new String[] {"biofuel_bucket", "crude_oil_bucket", "gasoline_bucket", "snow_chain"}) {
			var key = ResourceKey.create(Registries.RECIPE, DelicaCraft.id(name));
			helper.assertTrue(recipes.byKey(key).isPresent(), "missing recipe " + name);
		}
		helper.succeed();
	}

	@GameTest(structure = ARENA, maxTicks = 700)
	public void blastFurnaceRefinesCrudeOil(GameTestHelper helper) {
		BlockPos at = new BlockPos(1, 1, 1);
		helper.setBlock(at, Blocks.BLAST_FURNACE);
		BlastFurnaceBlockEntity furnace = helper.getBlockEntity(at, BlastFurnaceBlockEntity.class);
		furnace.setItem(0, new ItemStack(ModContent.CRUDE_OIL_BUCKET));
		furnace.setItem(1, new ItemStack(Items.COAL));
		helper.runAfterDelay(590, () -> helper.assertTrue(furnace.getItem(2).isEmpty(), "refined too quickly"));
		helper.succeedWhen(() -> helper.assertTrue(furnace.getItem(2).is(ModContent.GASOLINE_BUCKET), "no gasoline yet"));
	}

	private static final Input RIGHT = new Input(true, false, false, true, false, false, false);
	private static final Input HANDBRAKE_RIGHT = new Input(true, false, false, true, true, false, false);

	@GameTest(structure = ARENA)
	public void doesNotTurnOnTheSpot(GameTestHelper helper) {
		DelicaEntity delica = place(helper);
		delica.setInput(new Input(false, false, false, true, false, false, false));
		helper.runAfterDelay(15, () -> {
			helper.assertTrue(delica.getYRot() == 0.0F, "turned to " + delica.getYRot());
			helper.assertTrue(delica.getAttitude().steering(1.0F) > 0.9F, "front wheels did not steer");
			helper.succeed();
		});
	}

	@GameTest(structure = ARENA, maxTicks = 100)
	public void gripsWhenTurningOnStone(GameTestHelper helper) {
		// The centre of a car cuts a little inside its nose even with full grip.
		checkSlide(helper, Blocks.STONE, RIGHT, 0.0, 17.0);
	}

	@GameTest(structure = ARENA, maxTicks = 100)
	public void slidesWhenTurningOnIce(GameTestHelper helper) {
		checkSlide(helper, Blocks.ICE, RIGHT, 20.0, 100.0);
	}

	@GameTest(structure = ARENA, maxTicks = 100)
	public void handbrakeDrifts(GameTestHelper helper) {
		checkSlide(helper, Blocks.STONE, HANDBRAKE_RIGHT, 30.0, 130.0);
	}

	/**
	 * Drives off, then turns, and checks the largest angle between where the vehicle points and
	 * where it is actually going.
	 */
	private void checkSlide(GameTestHelper helper, Block ground, Input turning, double least, double most) {
		for (int x = 0; x < 32; x++) {
			for (int z = 0; z < 48; z++) {
				helper.setBlock(x, 0, z, ground);
			}
		}
		DelicaEntity delica = helper.spawn(ModContent.DELICA, new Vec3(22.0, 1.0, 5.0));
		delica.setFuel(DelicaEntity.MAX_FUEL);
		delica.setInput(FORWARD);
		int wait = 26; // long enough to reach speed even on ice
		helper.runAfterDelay(wait, () -> delica.setInput(turning));

		double[] largest = {0.0};
		Vec3[] last = {delica.position()};
		int[] ticks = {0};
		helper.onEachTick(() -> {
			Vec3 moved = delica.position().subtract(last[0]);
			last[0] = delica.position();
			if (++ticks[0] > wait + 1 && ticks[0] < wait + 22 && moved.horizontalDistance() > 0.1) {
				Vec3 heading = Vec3.directionFromRotation(0.0F, delica.getYRot());
				double cos = moved.normalize().dot(heading);
				largest[0] = Math.max(largest[0], Math.toDegrees(Math.acos(Math.clamp(cos, -1.0, 1.0))));
			}
		});
		helper.runAfterDelay(wait + 23, () -> {
			helper.assertTrue(largest[0] >= least && largest[0] <= most, "slid at up to " + largest[0] + " degrees");
			helper.assertTrue(delica.getYRot() > 10.0F, "hardly turned: " + delica.getYRot());
			helper.succeed();
		});
	}

	@GameTest(structure = ARENA, maxTicks = 100)
	public void stoppedOnSnowItOnlySpinsItsWheels(GameTestHelper helper) {
		DelicaEntity delica = placeOnSnow(helper, 0);
		delica.setChain(0, true);
		delica.setChain(1, true);
		delica.setChain(2, true); // three are not enough
		delica.setInput(FORWARD);
		Vec3 start = delica.position();
		helper.runAfterDelay(20, () -> {
			helper.assertTrue(delica.position().distanceTo(start) < 0.01, "moved to " + delica.position());
			float turned = delica.getAttitude().spin(0, 1.0F) - delica.getAttitude().spin(0, 0.0F);
			helper.assertTrue(turned > 0.5F, "wheels did not spin: " + turned);
			helper.succeed();
		});
	}

	@GameTest(structure = ARENA, maxTicks = 100)
	public void chainsOnAllWheelsRestoreTraction(GameTestHelper helper) {
		DelicaEntity delica = placeOnSnow(helper, 0);
		for (int wheel = 0; wheel < 4; wheel++) {
			delica.setChain(wheel, true);
		}
		checkSpeedAfter(helper, delica, DelicaEntity.CRUISE_SPEED);
	}

	@GameTest(structure = ARENA, maxTicks = 100)
	public void chainsHalveTheSpeedOffSnow(GameTestHelper helper) {
		DelicaEntity delica = place(helper);
		for (int wheel = 0; wheel < 4; wheel++) {
			delica.setChain(wheel, true);
		}
		checkSpeedAfter(helper, delica, DelicaEntity.CRUISE_SPEED * DelicaEntity.CHAINED_SPEED);
	}

	@GameTest(structure = ARENA, maxTicks = 100)
	public void evenOneChainHoldsItBackOffSnow(GameTestHelper helper) {
		DelicaEntity delica = place(helper);
		delica.setChain(2, true);
		checkSpeedAfter(helper, delica, DelicaEntity.CRUISE_SPEED * DelicaEntity.CHAINED_SPEED);
	}

	@GameTest(structure = ARENA, maxTicks = 130)
	public void chainsDoNotSlowItOnIce(GameTestHelper helper) {
		DelicaEntity delica = place(helper);
		for (int x = 0; x < 32; x++) {
			for (int z = 0; z < 48; z++) {
				helper.setBlock(x, 0, z, Blocks.PACKED_ICE);
			}
		}
		delica.setChain(0, true);
		delica.setInput(FORWARD);
		// Ice is slow to get going on; all that matters is passing the speed chains would cap it at.
		helper.succeedWhen(() -> helper.assertTrue(
				delica.getSpeed() > DelicaEntity.CRUISE_SPEED * DelicaEntity.CHAINED_SPEED + 0.05,
				"speed was " + delica.getSpeed()));
	}

	/** Driving onto snow without stopping still works, only slower. */
	@GameTest(structure = ARENA, maxTicks = 100)
	public void snowSlowsItDownWithoutChains(GameTestHelper helper) {
		DelicaEntity delica = placeOnSnow(helper, 10);
		checkSpeedAfter(helper, delica, DelicaEntity.CRUISE_SPEED * DelicaEntity.SNOW_SPEED);
	}

	@GameTest(structure = ARENA, maxTicks = 100)
	public void thinSnowLayersCountToo(GameTestHelper helper) {
		DelicaEntity delica = place(helper);
		for (int x = 0; x < 32; x++) {
			for (int z = 0; z < 48; z++) {
				helper.setBlock(x, 1, z, Blocks.SNOW);
			}
		}
		delica.setInput(FORWARD);
		Vec3 start = delica.position();
		helper.runAfterDelay(20, () -> {
			helper.assertTrue(delica.isOnSnow() && delica.position().distanceTo(start) < 0.01, "moved to " + delica.position());
			helper.succeed();
		});
	}

	@GameTest(structure = ARENA)
	public void chainsAreFittedWheelByWheel(GameTestHelper helper) {
		DelicaEntity delica = place(helper);
		Player player = helper.makeMockPlayer(GameType.SURVIVAL);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModContent.SNOW_CHAIN, 4));

		for (int wheel = 0; wheel < 4; wheel++) {
			aimAtWheel(player, delica, wheel);
			delica.interact(player, InteractionHand.MAIN_HAND, Vec3.ZERO);
			helper.assertTrue(delica.hasChain(wheel) && delica.getChainCount() == wheel + 1, "no chain on wheel " + wheel);
		}
		helper.assertTrue(player.getMainHandItem().isEmpty() && !player.isPassenger(), "fitting went wrong");

		TagValueOutput output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, helper.getLevel().registryAccess());
		delica.saveWithoutId(output);
		delica.setChain(0, false);
		delica.load(TagValueInput.create(ProblemReporter.DISCARDING, helper.getLevel().registryAccess(), output.buildResult()));
		helper.assertTrue(delica.getChainCount() == 4, "chains not saved");
		helper.succeed();
	}

	@GameTest(structure = ARENA)
	public void clickingAChainTakesItOffWithAnEmptyHandOrChains(GameTestHelper helper) {
		DelicaEntity delica = place(helper);
		for (int wheel = 0; wheel < 4; wheel++) {
			delica.setChain(wheel, true);
		}
		Player player = helper.makeMockPlayer(GameType.SURVIVAL);

		aimAtWheel(player, delica, 1);
		delica.interact(player, InteractionHand.MAIN_HAND, Vec3.ZERO);
		helper.assertTrue(!delica.hasChain(1) && delica.getChainCount() == 3, "empty hand did not take it off");
		helper.assertTrue(player.getInventory().countItem(ModContent.SNOW_CHAIN) == 1, "chain not given back");
		// The button still being held must neither put it back nor get the player in.
		delica.interact(player, InteractionHand.MAIN_HAND, Vec3.ZERO);
		helper.assertTrue(!delica.hasChain(1) && !player.isPassenger(), "a held button did more");

		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModContent.SNOW_CHAIN, 2));
		aimAtWheel(player, delica, 2);
		delica.interact(player, InteractionHand.MAIN_HAND, Vec3.ZERO);
		helper.assertTrue(!delica.hasChain(2), "chain in hand did not take it off");
		helper.assertTrue(player.getInventory().countItem(ModContent.SNOW_CHAIN) == 3, "chains held: "
				+ player.getInventory().countItem(ModContent.SNOW_CHAIN));
		helper.succeed();
	}

	/** Elsewhere on the vehicle an empty hand gets in, however many chains are fitted. */
	@GameTest(structure = ARENA)
	public void clickingTheDoorStillBoards(GameTestHelper helper) {
		DelicaEntity delica = place(helper);
		for (int wheel = 0; wheel < 4; wheel++) {
			delica.setChain(wheel, true);
		}
		Player player = helper.makeMockPlayer(GameType.SURVIVAL);
		player.setPos(delica.position().add(3.0, 0.0, 0.0));
		player.lookAt(EntityAnchorArgument.Anchor.EYES, delica.position().add(1.0, 1.5, 0.0));
		delica.interact(player, InteractionHand.MAIN_HAND, Vec3.ZERO);
		helper.assertTrue(player.isPassenger() && delica.getChainCount() == 4, "did not board");
		helper.succeed();
	}

	/** Stands the player beside a wheel, looking at it. At yaw 0, +x is left and +z forward. */
	private static void aimAtWheel(Player player, DelicaEntity delica, int wheel) {
		double x = wheel % 2 == 0 ? 1.0 : -1.0;
		double z = wheel < 2 ? 1.4 : -1.4;
		player.setPos(delica.position().add(x * 3.0, 0.0, z));
		player.lookAt(EntityAnchorArgument.Anchor.EYES, delica.position().add(x * 1.2, 0.45, z));
	}

	private static DelicaEntity placeOnSnow(GameTestHelper helper, int from) {
		DelicaEntity delica = place(helper);
		for (int x = 0; x < 32; x++) {
			for (int z = from; z < 48; z++) {
				helper.setBlock(x, 0, z, Blocks.SNOW_BLOCK);
			}
		}
		return delica;
	}

	private static void checkSpeedAfter(GameTestHelper helper, DelicaEntity delica, double expected) {
		delica.setInput(FORWARD);
		helper.runAfterDelay(40, () -> {
			helper.assertTrue(Math.abs(delica.getSpeed() - expected) < 0.02, "speed was " + delica.getSpeed());
			helper.succeed();
		});
	}

	@GameTest(structure = ARENA, maxTicks = 500)
	public void brewsTheThreeNosPotions(GameTestHelper helper) {
		BrewingStandBlockEntity plain = brew(helper, 1, Potions.WATER, Items.BLAZE_POWDER);
		BrewingStandBlockEntity stronger = brew(helper, 3, Nos.POTION, Items.REDSTONE);
		BrewingStandBlockEntity longer = brew(helper, 5, Nos.POTION, Items.GLOWSTONE_DUST);
		helper.succeedWhen(() -> {
			checkBoost(helper, plain.getItem(0), 0, 15);
			checkBoost(helper, stronger.getItem(0), 1, 15);
			checkBoost(helper, longer.getItem(0), 0, 60);
		});
	}

	private static BrewingStandBlockEntity brew(GameTestHelper helper, int x, Holder<Potion> potion, Item reagent) {
		BlockPos at = new BlockPos(x, 1, 1);
		helper.setBlock(at, Blocks.BREWING_STAND);
		BrewingStandBlockEntity stand = helper.getBlockEntity(at, BrewingStandBlockEntity.class);
		stand.setItem(0, PotionContents.createItemStack(Items.POTION, potion));
		stand.setItem(3, new ItemStack(reagent));
		stand.setItem(4, new ItemStack(Items.BLAZE_POWDER));
		return stand;
	}

	private static void checkBoost(GameTestHelper helper, ItemStack stack, int amplifier, int seconds) {
		var boost = Nos.boostOf(stack);
		helper.assertTrue(boost != null && boost.getAmplifier() == amplifier && boost.getDuration() == seconds * 20,
				"brewed " + stack + " " + boost);
	}

	@GameTest(structure = ARENA, maxTicks = 100)
	public void nosDoublesTheSpeed(GameTestHelper helper) {
		checkBoostedSpeed(helper, 1);
	}

	@GameTest(structure = ARENA, maxTicks = 100)
	public void nosTwoTriplesTheSpeed(GameTestHelper helper) {
		checkBoostedSpeed(helper, 2);
	}

	private void checkBoostedSpeed(GameTestHelper helper, int level) {
		DelicaEntity delica = place(helper);
		delica.startBoost(level, 300);
		delica.setInput(FORWARD);
		helper.runAfterDelay(20, () -> {
			double expected = DelicaEntity.CRUISE_SPEED * (1 + level);
			helper.assertTrue(Math.abs(delica.getSpeed() - expected) < 0.02, "speed was " + delica.getSpeed());
			helper.succeed();
		});
	}

	/** Even at full NOS speed a wall too tall to climb, one block thick, stops it. */
	@GameTest(structure = ARENA, maxTicks = 100)
	public void nosDoesNotCarryItThroughATallWall(GameTestHelper helper) {
		wall(helper, 30, 5, 1);
		DelicaEntity delica = place(helper);
		delica.startBoost(2, 300);
		delica.setInput(SPRINT);
		helper.runAfterDelay(60, () -> {
			Vec3 at = helper.relativeVec(delica.position());
			helper.assertTrue(at.z <= 30 - 2.25 + 0.01, "got to " + at);
			helper.succeed();
		});
	}

	@GameTest(structure = ARENA, maxTicks = 400)
	public void theDriverFiresThePotionInTheSlot(GameTestHelper helper) {
		DelicaEntity delica = place(helper);
		Player driver = helper.makeMockPlayer(GameType.SURVIVAL);
		driver.setPos(delica.position().add(-2.0, 0.0, 0.7));
		helper.assertTrue(driver.startRiding(delica), "could not board");
		Player passenger = helper.makeMockPlayer(GameType.SURVIVAL);
		passenger.setPos(delica.position().add(2.0, 0.0, 0.7));
		helper.assertTrue(passenger.startRiding(delica), "could not board");

		delica.getNosSlot().setItem(0, PotionContents.createItemStack(Items.POTION, Nos.POTION_II));
		delica.fireNos(passenger);
		helper.assertTrue(delica.getNosTicks() == 0, "a passenger fired it");
		delica.fireNos(driver);
		helper.assertTrue(delica.getNosLevel() == 2 && delica.getNosTicks() == 300, "boost " + delica.getNosLevel());
		helper.assertTrue(delica.getNosSlot().getItem(0).isEmpty(), "potion not used up");
		helper.assertTrue(driver.getInventory().countItem(Items.GLASS_BOTTLE) == 1, "no bottle back");

		// A creative driver uses the potion up as well.
		driver.getAbilities().instabuild = true;
		delica.startBoost(0, 0);
		delica.getNosSlot().setItem(0, PotionContents.createItemStack(Items.POTION, Nos.POTION_II));
		delica.fireNos(driver);
		helper.assertTrue(delica.getNosSlot().getItem(0).isEmpty() && delica.getNosLevel() == 2, "creative kept the potion");
		driver.getAbilities().instabuild = false;

		// A second potion is not wasted while the first still runs.
		delica.getNosSlot().setItem(0, PotionContents.createItemStack(Items.POTION, Nos.POTION));
		delica.fireNos(driver);
		helper.assertTrue(!delica.getNosSlot().getItem(0).isEmpty(), "second potion wasted");

		helper.runAfterDelay(310, () -> {
			helper.assertTrue(delica.getNosLevel() == 0, "still boosting");
			helper.succeed();
		});
	}

	@GameTest(structure = ARENA)
	public void onlyNosGoesInTheNosSlot(GameTestHelper helper) {
		DelicaEntity delica = place(helper);
		Player player = helper.makeMockPlayer(GameType.SURVIVAL);
		DelicaMenu menu = new DelicaMenu(1, player.getInventory(), delica.getCargo(), delica.getNosSlot());
		var slot = menu.getSlot(DelicaMenu.NOS_SLOT);
		helper.assertTrue(!slot.mayPlace(PotionContents.createItemStack(Items.POTION, Potions.WATER)), "took water");
		helper.assertTrue(!slot.mayPlace(new ItemStack(Items.DIAMOND)), "took a diamond");

		player.getInventory().setItem(0, PotionContents.createItemStack(Items.POTION, Nos.POTION));
		menu.quickMoveStack(player, menu.slots.size() - 9); // shift-click the first hotbar slot
		helper.assertTrue(Nos.boostOf(delica.getNosSlot().getItem(0)) != null, "shift-click missed the slot");

		TagValueOutput output = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, helper.getLevel().registryAccess());
		delica.saveWithoutId(output);
		delica.getNosSlot().setItem(0, ItemStack.EMPTY);
		delica.load(TagValueInput.create(ProblemReporter.DISCARDING, helper.getLevel().registryAccess(), output.buildResult()));
		helper.assertTrue(Nos.boostOf(delica.getNosSlot().getItem(0)) != null, "potion not saved");
		helper.succeed();
	}

	@GameTest(structure = ARENA)
	public void attacksOnThoseAboardDamageTheVehicle(GameTestHelper helper) {
		DelicaEntity delica = place(helper);
		ServerLevel level = helper.getLevel();
		Player player = helper.makeMockPlayer(GameType.SURVIVAL);
		Zombie zombie = helper.spawn(EntityTypes.ZOMBIE, new Vec3(2.0, 1.0, 40.0));
		zombie.setNoAi(true);

		Player onFoot = helper.makeMockPlayer(GameType.SURVIVAL);
		onFoot.hurtServer(level, level.damageSources().mobAttack(zombie), 8.0F);
		helper.assertTrue(onFoot.getHealth() < onFoot.getMaxHealth() && delica.getWear() == 0, "no control: unharmed on foot");

		helper.assertTrue(player.startRiding(delica), "could not board");
		player.hurtServer(level, level.damageSources().mobAttack(zombie), 20.0F);
		helper.assertTrue(player.getHealth() == player.getMaxHealth(), "hurt while aboard");
		helper.assertTrue(delica.getWear() == 20, "wear " + delica.getWear());

		// The same blast reaching someone else aboard is not counted twice.
		delica.takeHit(level, 20.0F);
		helper.assertTrue(delica.getWear() == 20, "counted twice: " + delica.getWear());

		// Drowning is not an attack.
		player.hurtServer(level, level.damageSources().drown(), 2.0F);
		helper.assertTrue(player.getHealth() < player.getMaxHealth() && delica.getWear() == 20, "shielded from drowning");
		zombie.discard();
		helper.succeed();
	}

	@GameTest(structure = ARENA)
	public void anEmptyVehicleIsDamagedByMobs(GameTestHelper helper) {
		DelicaEntity delica = place(helper);
		Zombie zombie = helper.spawn(EntityTypes.ZOMBIE, new Vec3(2.0, 1.0, 40.0));
		zombie.setNoAi(true);
		delica.hurtServer(helper.getLevel(), helper.getLevel().damageSources().mobAttack(zombie), 3.0F);
		helper.assertTrue(!delica.isRemoved() && delica.getWear() == 3, "wear " + delica.getWear());
		zombie.discard();
		helper.succeed();
	}

	/** A hundred hearts: 67 zombie blows of 3 points, or one of 200. */
	@GameTest(structure = ARENA)
	public void lastsAHundredHearts(GameTestHelper helper) {
		DelicaEntity delica = place(helper);
		delica.takeHit(helper.getLevel(), 199.0F);
		helper.assertTrue(!delica.isRemoved() && delica.getConditionPercent() == 1, "condition " + delica.getConditionPercent());
		delica.setWear(DelicaEntity.MAX_WEAR - 1);
		helper.assertTrue(DelicaEntity.MAX_WEAR == 200, "not a hundred hearts");
		DelicaEntity second = place(helper, new Vec3(8.0, 1.0, 25.0));
		second.takeHit(helper.getLevel(), 200.0F);
		helper.assertTrue(second.isRemoved(), "survived two hundred points");
		delica.discard();
		helper.succeed();
	}

	@GameTest(structure = ARENA)
	public void aWreckSpillsEverything(GameTestHelper helper) {
		DelicaEntity delica = place(helper);
		delica.getCargo().setItem(0, new ItemStack(Items.DIAMOND, 3));
		delica.getNosSlot().setItem(0, PotionContents.createItemStack(Items.POTION, Nos.POTION));
		delica.setChain(0, true);
		Player player = helper.makeMockPlayer(GameType.SURVIVAL);
		helper.assertTrue(player.startRiding(delica), "could not board");

		delica.setWear(DelicaEntity.MAX_WEAR - 1);
		delica.takeHit(helper.getLevel(), 4.0F);
		helper.assertTrue(delica.isRemoved() && !player.isPassenger(), "still standing");

		var items = helper.getLevel().getEntitiesOfClass(ItemEntity.class, delica.getBoundingBox().inflate(6.0));
		helper.assertTrue(items.stream().anyMatch(i -> i.getItem().is(Items.DIAMOND)), "no diamonds: " + items);
		helper.assertTrue(items.stream().anyMatch(i -> i.getItem().is(Items.POTION)), "no potion: " + items);
		helper.assertTrue(items.stream().anyMatch(i -> i.getItem().is(ModContent.SNOW_CHAIN)), "no chain: " + items);
		helper.assertTrue(items.stream().noneMatch(i -> i.getItem().is(ModContent.DELICA_ITEM)), "the vehicle survived");
		items.forEach(ItemEntity::discard);
		helper.succeed();
	}

	@GameTest(structure = ARENA)
	public void fiveIronIngotsRepairItCompletely(GameTestHelper helper) {
		DelicaEntity delica = place(helper);
		delica.setWear(DelicaEntity.MAX_WEAR - 1);
		Player player = helper.makeMockPlayer(GameType.SURVIVAL);
		player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_INGOT, 6));

		for (int ingot = 1; ingot <= 5; ingot++) {
			helper.assertTrue(delica.getWear() > 0, "repaired after only " + (ingot - 1));
			delica.interact(player, InteractionHand.MAIN_HAND, Vec3.ZERO);
		}
		helper.assertTrue(delica.getWear() == 0 && player.getMainHandItem().getCount() == 1, "wear " + delica.getWear());

		// An undamaged vehicle takes no iron, and the click does not put the player inside.
		var result = delica.interact(player, InteractionHand.MAIN_HAND, Vec3.ZERO);
		helper.assertTrue(result == InteractionResult.CONSUME && player.getMainHandItem().getCount() == 1
				&& !player.isPassenger(), "iron used on a sound vehicle");
		helper.succeed();
	}

	@GameTest(structure = ARENA)
	public void craftsThePartsAndTheDelica(GameTestHelper helper) {
		Item iron = Items.IRON_INGOT;
		Item none = Items.AIR;
		Item r = ModContent.RUBBER;
		Item w = ModContent.WHEEL;
		Item a = ModContent.AXLE;

		checkCraft(helper, ModContent.AXLE, none, none, none, iron, Items.COPPER_INGOT, iron, none, none, none);
		checkCraft(helper, ModContent.AXLE, none, iron, none, none, Items.COPPER_INGOT, none, none, iron, none);
		checkCraft(helper, ModContent.WHEEL, none, r, none, r, iron, r, none, r, none);
		checkCraft(helper, ModContent.ENGINE, none, iron, none, iron, Items.BLAST_FURNACE, iron, none, iron, none);
		checkCraft(helper, ModContent.DELICA_ITEM, w, a, w, iron, ModContent.ENGINE, iron, w, a, w);
		helper.succeed();
	}

	private static void checkCraft(GameTestHelper helper, Item result, Item... grid) {
		var input = CraftingInput.of(3, 3, Arrays.stream(grid).map(ItemStack::new).toList());
		var recipe = helper.getLevel().recipeAccess().getRecipeFor(RecipeType.CRAFTING, input, helper.getLevel());
		helper.assertTrue(recipe.isPresent(), "no recipe for " + result);
		ItemStack crafted = recipe.get().value().assemble(input);
		helper.assertTrue(crafted.is(result) && crafted.getCount() == 1, "crafted " + crafted + " instead of " + result);
	}

	@GameTest(structure = ARENA, maxTicks = 300)
	public void aFurnaceMakesRubberFromSlime(GameTestHelper helper) {
		BlockPos at = new BlockPos(1, 1, 1);
		helper.setBlock(at, Blocks.FURNACE);
		FurnaceBlockEntity furnace = helper.getBlockEntity(at, FurnaceBlockEntity.class);
		furnace.setItem(0, new ItemStack(Items.SLIME_BALL));
		furnace.setItem(1, new ItemStack(Items.COAL));
		helper.succeedWhen(() -> helper.assertTrue(furnace.getItem(2).is(ModContent.RUBBER), "no rubber yet"));
	}

	@GameTest
	public void withoutSprintingTheEngineStaysInFirst(GameTestHelper helper) {
		DelicaGearbox gearbox = new DelicaGearbox();
		helper.assertTrue(gearbox.rpm() == DelicaGearbox.IDLE_RPM, "not idling");
		for (int tick = 0; tick < 200; tick++) {
			// Also well beyond the cruising speed, as with NOS.
			gearbox.tick(tick < 100 ? DelicaEntity.CRUISE_SPEED : 1.5, true, false, false);
			helper.assertTrue(gearbox.gear() == 1, "changed up to " + gearbox.gear());
		}
		helper.succeed();
	}

	@GameTest
	public void sprintingChangesUpThroughThreeGears(GameTestHelper helper) {
		DelicaGearbox gearbox = new DelicaGearbox();
		int[] ticksIn = new int[DelicaGearbox.GEARS];
		float beforeChange = 0.0F;
		for (int tick = 0; tick < 120; tick++) {
			int gear = gearbox.gear();
			float rpm = gearbox.rpm();
			// The vehicle itself takes under two seconds to reach full speed.
			gearbox.tick(Math.min(DelicaEntity.SPRINT_SPEED, tick * 0.04), true, true, false);
			helper.assertTrue(gearbox.gear() == gear || gearbox.gear() == gear + 1, "skipped a gear");
			if (gearbox.gear() != gear) {
				beforeChange = rpm;
			} else if (gearbox.isShifting() && gearbox.gear() == 2) {
				helper.assertTrue(gearbox.rpm() < beforeChange + 1.0F, "revs did not drop on changing up");
			}
			ticksIn[gearbox.gear() - 1]++;
		}
		helper.assertTrue(gearbox.gear() == 3, "ended in gear " + gearbox.gear());
		helper.assertTrue(ticksIn[0] >= 20 && ticksIn[1] >= 12, "gears too short: " + Arrays.toString(ticksIn));

		// Letting go of everything, it changes back down to first and settles at idle.
		for (int tick = 0; tick < 100; tick++) {
			gearbox.tick(Math.max(0.0, 1.0 - tick * 0.03), false, false, false);
		}
		helper.assertTrue(gearbox.gear() == 1 && gearbox.rpm() == DelicaGearbox.IDLE_RPM,
				"gear " + gearbox.gear() + " at " + gearbox.rpm());
		helper.succeed();
	}

	@GameTest
	public void theEngineLoopsCoverEveryEngineSpeed(GameTestHelper helper) {
		for (float rpm = DelicaGearbox.IDLE_RPM; rpm <= DelicaGearbox.MAX_RPM; rpm += 10) {
			double power = 0.0;
			for (DelicaGearbox.Layer layer : DelicaGearbox.Layer.values()) {
				float weight = layer.weight(rpm);
				power += weight * weight;
				float pitch = layer.pitch(rpm);
				// The game cannot play a sound outside this range of pitches.
				helper.assertTrue(weight == 0.0F || pitch > 0.5F && pitch < 2.0F, layer + " cannot play " + rpm);
			}
			helper.assertTrue(Math.abs(power - 1.0) < 1.0E-3, "uneven mix at " + rpm);
		}
		helper.succeed();
	}

	@GameTest(structure = ARENA)
	public void theEngineRunsWithADriverAndFuel(GameTestHelper helper) {
		DelicaEntity delica = place(helper);
		helper.runAfterDelay(3, () -> {
			helper.assertTrue(!delica.isEngineRunning(), "running without a driver");
			Player driver = helper.makeMockPlayer(GameType.SURVIVAL);
			driver.setPos(delica.position().add(-2.0, 0.0, 0.7)); // at the driver's door
			helper.assertTrue(driver.startRiding(delica), "could not board");
			helper.runAfterDelay(3, () -> {
				helper.assertTrue(delica.isEngineRunning(), "not running with a driver");
				delica.setFuel(0);
				helper.runAfterDelay(3, () -> {
					helper.assertTrue(!delica.isEngineRunning(), "running without fuel");
					helper.succeed();
				});
			});
		});
	}

	@GameTest(structure = ARENA, maxTicks = 100)
	public void headlightsLightTheRoadAndGoOutAgain(GameTestHelper helper) {
		DelicaEntity delica = place(helper);
		Player driver = helper.makeMockPlayer(GameType.SURVIVAL);
		driver.setPos(delica.position().add(-2.0, 0.0, 0.7)); // at the driver's door
		helper.assertTrue(driver.startRiding(delica), "could not board");
		Player passenger = helper.makeMockPlayer(GameType.SURVIVAL);
		passenger.setPos(delica.position());
		passenger.startRiding(delica);
		// A wall some way ahead: the lights must stay in front of it.
		wall(helper, 14, 3, 1);

		helper.runAfterDelay(3, () -> {
			delica.toggleHeadlights(passenger);
			helper.assertTrue(!delica.isHeadlightsOn(), "a passenger switched the lights");
			delica.toggleHeadlights(driver);
			helper.assertTrue(delica.isHeadlightsOn(), "lights not on");
			helper.runAfterDelay(6, () -> {
				int lit = 0;
				for (int x = 0; x < 32; x++) {
					for (int y = 1; y < 6; y++) {
						for (int z = 0; z < 48; z++) {
							if (helper.getBlockState(new BlockPos(x, y, z)).is(Blocks.LIGHT)) {
								lit++;
								helper.assertTrue(z < 14, "a light inside the wall at " + z);
							}
						}
					}
				}
				helper.assertTrue(lit >= 2 && lit == delica.getHeadlights().count(), "lit " + lit);
				helper.assertTrue(helper.getBlockState(new BlockPos(8, 1, 14)).is(Blocks.STONE), "the wall was replaced");

				delica.toggleHeadlights(driver);
				for (int x = 0; x < 32; x++) {
					for (int y = 1; y < 6; y++) {
						for (int z = 0; z < 48; z++) {
							helper.assertTrue(!helper.getBlockState(new BlockPos(x, y, z)).is(Blocks.LIGHT), "a light was left at " + z);
						}
					}
				}
				helper.succeed();
			});
		});
	}

	@GameTest(structure = ARENA, maxTicks = 100)
	public void headlightsAreRemovedWithTheVehicle(GameTestHelper helper) {
		DelicaEntity delica = place(helper);
		Player driver = helper.makeMockPlayer(GameType.SURVIVAL);
		driver.setPos(delica.position().add(-2.0, 0.0, 0.7));
		helper.assertTrue(driver.startRiding(delica), "could not board");
		helper.runAfterDelay(3, () -> {
			delica.toggleHeadlights(driver);
			helper.runAfterDelay(6, () -> {
				helper.assertTrue(delica.getHeadlights().count() > 0, "no lights");
				driver.stopRiding();
				delica.discard();
				for (int x = 0; x < 32; x++) {
					for (int z = 0; z < 48; z++) {
						helper.assertTrue(!helper.getBlockState(new BlockPos(x, 2, z)).is(Blocks.LIGHT), "a light was left at " + z);
					}
				}
				helper.succeed();
			});
		});
	}

	@GameTest(structure = ARENA)
	public void dyesPaintTheBodywork(GameTestHelper helper) {
		DelicaEntity delica = place(helper);
		Player player = helper.makeMockPlayer(GameType.SURVIVAL);
		player.setPos(delica.position().add(-2.0, 0.0, 0.7));
		helper.assertTrue(delica.getColor() == null, "not white to begin with");

		ItemStack red = dye("red", 2);
		player.setItemInHand(InteractionHand.MAIN_HAND, red);
		helper.assertTrue(delica.interact(player, InteractionHand.MAIN_HAND, delica.position()).consumesAction(), "dye refused");
		helper.assertTrue(delica.getColor() == DyeColor.RED && red.getCount() == 1, "colour " + delica.getColor() + ", dye left " + red.getCount());
		helper.assertTrue(player.getVehicle() == null, "got in");

		// The same colour again costs nothing.
		delica.interact(player, InteractionHand.MAIN_HAND, delica.position());
		helper.assertTrue(red.getCount() == 1, "used a dye on the colour it already had");

		// Another colour paints over it; white goes back to the original.
		ItemStack blue = dye("blue");
		player.setItemInHand(InteractionHand.MAIN_HAND, blue);
		delica.interact(player, InteractionHand.MAIN_HAND, delica.position());
		helper.assertTrue(delica.getColor() == DyeColor.BLUE && blue.isEmpty(), "blue " + delica.getColor());
		player.setItemInHand(InteractionHand.MAIN_HAND, dye("white"));
		delica.interact(player, InteractionHand.MAIN_HAND, delica.position());
		helper.assertTrue(delica.getColor() == null, "not white again");

		// The colour survives being saved and loaded.
		delica.setColor(DyeColor.GREEN);
		TagValueOutput out = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, helper.getLevel().registryAccess());
		delica.saveWithoutId(out);
		DelicaEntity loaded = helper.spawn(ModContent.DELICA, new Vec3(8.0, 1.0, 20.0));
		loaded.load(TagValueInput.create(ProblemReporter.DISCARDING, helper.getLevel().registryAccess(), out.buildResult()));
		helper.assertTrue(loaded.getColor() == DyeColor.GREEN, "loaded " + loaded.getColor());
		loaded.discard();
		helper.succeed();
	}

	private static ItemStack dye(String colour) {
		return dye(colour, 1);
	}

	private static ItemStack dye(String colour, int count) {
		return new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(
				net.minecraft.resources.Identifier.withDefaultNamespace(colour + "_dye")), count);
	}

	@GameTest(structure = ARENA)
	public void aNameTagWritesTheNumberPlate(GameTestHelper helper) {
		DelicaEntity delica = place(helper);
		Player player = helper.makeMockPlayer(GameType.SURVIVAL);
		player.setPos(delica.position().add(-2.0, 0.0, 0.7));
		helper.assertTrue(delica.getPlate().isEmpty(), "not blank to begin with");

		// A tag that has not been named does nothing, and does not board either.
		ItemStack blank = new ItemStack(Items.NAME_TAG);
		player.setItemInHand(InteractionHand.MAIN_HAND, blank);
		delica.interact(player, InteractionHand.MAIN_HAND, delica.position());
		helper.assertTrue(delica.getPlate().isEmpty() && blank.getCount() == 1 && player.getVehicle() == null, "blank tag did something");

		ItemStack tag = new ItemStack(Items.NAME_TAG, 2);
		tag.set(DataComponents.CUSTOM_NAME, Component.literal("  ab 123 "));
		player.setItemInHand(InteractionHand.MAIN_HAND, tag);
		helper.assertTrue(delica.interact(player, InteractionHand.MAIN_HAND, delica.position()).consumesAction(), "tag refused");
		helper.assertTrue(delica.getPlate().equals("AB 123") && tag.getCount() == 1, "plate '" + delica.getPlate() + "', tags " + tag.getCount());
		helper.assertTrue(player.getVehicle() == null, "got in");

		// A long name is cut to what fits.
		tag.set(DataComponents.CUSTOM_NAME, Component.literal("A very long name indeed"));
		delica.interact(player, InteractionHand.MAIN_HAND, delica.position());
		helper.assertTrue(delica.getPlate().length() == DelicaEntity.PLATE_LENGTH, "plate '" + delica.getPlate() + "'");

		// Saved and loaded.
		TagValueOutput out = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, helper.getLevel().registryAccess());
		delica.saveWithoutId(out);
		DelicaEntity loaded = helper.spawn(ModContent.DELICA, new Vec3(8.0, 1.0, 20.0));
		loaded.load(TagValueInput.create(ProblemReporter.DISCARDING, helper.getLevel().registryAccess(), out.buildResult()));
		helper.assertTrue(loaded.getPlate().equals(delica.getPlate()), "loaded '" + loaded.getPlate() + "'");
		loaded.discard();
		helper.succeed();
	}

	/** Floor over the whole arena. */
	private static DelicaEntity place(GameTestHelper helper) {
		return place(helper, new Vec3(8.0, 1.0, 5.0));
	}

	private static DelicaEntity place(GameTestHelper helper, Vec3 at) {
		for (int x = 0; x < 32; x++) {
			for (int z = 0; z < 48; z++) {
				if (helper.getBlockState(new BlockPos(x, 1, z)).isAir()) {
					helper.setBlock(x, 0, z, Blocks.STONE);
				}
			}
		}
		DelicaEntity delica = helper.spawn(ModContent.DELICA, at);
		delica.setFuel(DelicaEntity.MAX_FUEL);
		return delica;
	}

	private static void wall(GameTestHelper helper, int z, int height, int depth) {
		for (int x = 0; x < 32; x++) {
			for (int y = 1; y <= height; y++) {
				for (int d = 0; d < depth; d++) {
					helper.setBlock(x, y, z + d, Blocks.STONE);
				}
			}
		}
	}
}
