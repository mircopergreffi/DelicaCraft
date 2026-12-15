package io.github.mircopergreffi.delicacraft;

import java.util.stream.Stream;

import net.minecraft.core.component.DataComponents;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.component.ItemContainerContents;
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

	/** Like a shulker box, so that luggage cannot be nested inside luggage without end. */
	@Override
	public boolean canFitInsideContainerItems() {
		return false;
	}

	/** A lost item spills its luggage and chains, as a shulker box spills its contents. */
	@Override
	public void onDestroyed(ItemEntity entity) {
		ItemContainerContents contents = entity.getItem().getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY);
		StoredState state = entity.getItem().get(ModContent.STORED_STATE);
		int chains = state == null ? 0 : Integer.bitCount(state.chains() & 15);
		ItemUtils.onContainerDestroyed(entity, Stream.concat(
				contents.nonEmptyItemCopyStream(),
				chains > 0 ? Stream.of(new ItemStack(ModContent.SNOW_CHAIN, chains)) : Stream.empty()));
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
		delica.restoreFrom(context.getItemInHand());
		delica.snapTo(position.x, position.y, position.z, yaw, 0.0F);
		level.addFreshEntity(delica);
		ItemStack stack = context.getItemInHand();
		if (stack.has(DataComponents.CONTAINER) || stack.has(ModContent.STORED_STATE)) {
			stack.shrink(1); // the contents move into the vehicle, so that even creative cannot copy them
		} else {
			stack.consume(1, context.getPlayer());
		}
		return InteractionResult.SUCCESS;
	}
}
