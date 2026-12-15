package io.github.mircopergreffi.delicacraft;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LightBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * The light the headlamps throw. The game has no moving lights, so a few invisible light blocks
 * are kept along the road ahead of the vehicle: only ever in empty air, and every one is
 * remembered, so that it is taken away again when the lamps go out, the vehicle leaves, or is
 * loaded again after a restart.
 */
public final class Headlights {
	/** How far ahead of the nose each light is, and how bright. */
	private static final int[] DISTANCE = {3, 6, 10, 15};
	private static final int[] BRIGHTNESS = {11, 13, 13, 12};
	private static final double NOSE = 2.3;
	private static final double LAMP_HEIGHT = 1.2;

	private final Set<BlockPos> placed = new HashSet<>();

	/** Brings the lights up to date with where the vehicle is and whether the lamps are on. */
	public void update(DelicaEntity delica, boolean on) {
		if (!on && this.placed.isEmpty() || !(delica.level() instanceof ServerLevel level)) {
			return;
		}
		Map<BlockPos, Integer> wanted = on ? this.wanted(level, delica) : Map.of();

		for (Iterator<BlockPos> it = this.placed.iterator(); it.hasNext();) {
			BlockPos pos = it.next();
			if (wanted.containsKey(pos) || !level.hasChunkAt(pos)) {
				continue; // kept, or to be taken away once its chunk is back
			}
			if (level.getBlockState(pos).is(Blocks.LIGHT)) {
				level.setBlock(pos, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
			}
			it.remove();
		}
		wanted.forEach((pos, brightness) -> {
			BlockState light = Blocks.LIGHT.defaultBlockState().setValue(LightBlock.LEVEL, brightness);
			BlockState now = level.getBlockState(pos);
			if (now.equals(light) || (now.isAir() || now.is(Blocks.LIGHT) && this.placed.contains(pos))
					&& level.setBlock(pos, light, Block.UPDATE_CLIENTS)) {
				this.placed.add(pos);
			}
		});
	}

	/** Takes every light away that can be reached. */
	void clear(DelicaEntity delica) {
		this.update(delica, false);
	}

	boolean isLit(BlockPos pos) {
		return this.placed.contains(pos);
	}

	public int count() {
		return this.placed.size();
	}

	List<Long> save() {
		List<Long> positions = new ArrayList<>();
		this.placed.forEach(pos -> positions.add(pos.asLong()));
		return positions;
	}

	void load(List<Long> positions) {
		positions.forEach(position -> this.placed.add(BlockPos.of(position)));
	}

	private Map<BlockPos, Integer> wanted(ServerLevel level, DelicaEntity delica) {
		Vec3 forward = Vec3.directionFromRotation(0.0F, delica.getYRot());
		Vec3 start = delica.position().add(0.0, LAMP_HEIGHT, 0.0).add(forward.scale(NOSE));
		Vec3 end = start.add(forward.scale(DISTANCE[DISTANCE.length - 1] + 1));
		var hit = level.clip(new ClipContext(start, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, delica));
		double reach = hit.getType() == HitResult.Type.MISS ? Double.MAX_VALUE : hit.getLocation().distanceTo(start);

		Map<BlockPos, Integer> wanted = new HashMap<>();
		for (int i = 0; i < DISTANCE.length; i++) {
			// Stop short of a wall, so that the light is in front of it and not inside.
			double distance = Math.min(DISTANCE[i], reach - 0.7);
			if (distance < 0.3) {
				continue;
			}
			BlockPos pos = BlockPos.containing(start.add(forward.scale(distance)));
			for (BlockPos candidate : new BlockPos[] {pos, pos.above()}) {
				BlockState state = level.getBlockState(candidate);
				if (state.isAir() || this.placed.contains(candidate) && state.is(Blocks.LIGHT)) {
					wanted.merge(candidate, BRIGHTNESS[i], Math::max);
					break;
				}
			}
		}
		return wanted;
	}
}
