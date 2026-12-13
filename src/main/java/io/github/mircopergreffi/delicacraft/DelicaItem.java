package io.github.mircopergreffi.delicacraft;

import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** Places a Delica on the clicked block, facing the way the player is looking. */
public class DelicaItem extends Item {
	public DelicaItem(Properties properties) {
		super(properties);
	}

	@Override
	public InteractionResult useOn(UseOnContext context) {
		Level level = context.getLevel();
		if (level.isClientSide()) {
			return InteractionResult.SUCCESS;
		}

		DelicaEntity delica = ModContent.DELICA.create(level, EntitySpawnReason.SPAWN_ITEM_USE);
		if (delica == null) {
			return InteractionResult.FAIL;
		}
		Vec3 position = context.getClickLocation();
		float yaw = context.getRotation();
		if (!delica.isFree(position, yaw)) {
			return InteractionResult.FAIL; // not enough room
		}
		delica.snapTo(position.x, position.y, position.z, yaw, 0.0F);
		level.addFreshEntity(delica);
		context.getItemInHand().consume(1, context.getPlayer());
		return InteractionResult.SUCCESS;
	}
}
