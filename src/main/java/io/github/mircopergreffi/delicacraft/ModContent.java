package io.github.mircopergreffi.delicacraft;

import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;

public final class ModContent {
	public static final ResourceKey<EntityType<?>> DELICA_ENTITY_KEY =
			ResourceKey.create(Registries.ENTITY_TYPE, DelicaCraft.id("delica"));
	public static final ResourceKey<Item> DELICA_ITEM_KEY =
			ResourceKey.create(Registries.ITEM, DelicaCraft.id("delica"));

	public static final EntityType<DelicaEntity> DELICA = Registry.register(
			BuiltInRegistries.ENTITY_TYPE,
			DELICA_ENTITY_KEY,
			EntityType.Builder.<DelicaEntity>of(DelicaEntity::new, MobCategory.MISC)
					.noLootTable()
					.sized(DelicaEntity.WIDTH, DelicaEntity.HEIGHT)
					.clientTrackingRange(10)
					.build(DELICA_ENTITY_KEY));

	public static final Item DELICA_ITEM = Registry.register(
			BuiltInRegistries.ITEM,
			DELICA_ITEM_KEY,
			new DelicaItem(new Item.Properties().setId(DELICA_ITEM_KEY).stacksTo(1)));

	private ModContent() {
	}

	/** Loading this class registers its contents; this adds what has to happen on top. */
	static void register() {
		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.TOOLS_AND_UTILITIES)
				.register(output -> output.accept(DELICA_ITEM));
	}
}
