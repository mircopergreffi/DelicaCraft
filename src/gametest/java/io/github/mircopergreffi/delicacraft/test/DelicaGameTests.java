package io.github.mircopergreffi.delicacraft.test;

import io.github.mircopergreffi.delicacraft.DelicaEntity;
import io.github.mircopergreffi.delicacraft.ModContent;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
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

	@GameTest(structure = ARENA, maxTicks = 100)
	public void climbsOverThreeHighWall(GameTestHelper helper) {
		wall(helper, 14, 3, 1);
		DelicaEntity delica = place(helper);
		delica.setInput(FORWARD);
		helper.succeedWhen(() -> {
			Vec3 at = helper.relativeVec(delica.position());
			helper.assertTrue(at.z > 20 && at.y < 1.01, "stuck at " + at);
		});
	}

	@GameTest(structure = ARENA, maxTicks = 100)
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

	@GameTest(structure = ARENA, maxTicks = 100)
	public void climbsThreeHighWallAtThirtyDegrees(GameTestHelper helper) {
		climbAtAnAngle(helper, 30.0F);
	}

	@GameTest(structure = ARENA, maxTicks = 100)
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
		helper.runAfterDelay(55, () -> delica.setInput(Input.EMPTY));
		helper.runAfterDelay(110, () -> {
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

	/** Floor over the whole arena. */
	private static DelicaEntity place(GameTestHelper helper) {
		return place(helper, new Vec3(8.0, 1.0, 5.0));
	}

	private static DelicaEntity place(GameTestHelper helper, Vec3 at) {
		for (int x = 0; x < 32; x++) {
			for (int z = 0; z < 48; z++) {
				if (helper.getBlockState(new net.minecraft.core.BlockPos(x, 1, z)).isAir()) {
					helper.setBlock(x, 0, z, Blocks.STONE);
				}
			}
		}
		return helper.spawn(ModContent.DELICA, at);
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
