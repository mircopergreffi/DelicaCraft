package io.github.mircopergreffi.delicacraft;

import java.util.function.Function;

import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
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

	public static final Item BIOFUEL_BUCKET = registerItem("biofuel_bucket", properties -> new FuelBucketItem(properties, 1));
	/** Not a fuel yet: it has to be refined in a blast furnace. */
	public static final Item CRUDE_OIL_BUCKET = registerItem("crude_oil_bucket", Item::new);
	public static final Item GASOLINE_BUCKET = registerItem("gasoline_bucket", properties -> new FuelBucketItem(properties, 4));

	/** One per wheel; four make a set. */
	public static final Item SNOW_CHAIN = registerItem("snow_chain", 4, Item::new);

	public static final MenuType<DelicaMenu> DELICA_MENU = Registry.register(
			BuiltInRegistries.MENU, DelicaCraft.id("delica"), new MenuType<>(DelicaMenu::new, FeatureFlags.VANILLA_SET));

	/** The tank and chains of a broken Delica; its luggage uses the vanilla container component. */
	public static final DataComponentType<StoredState> STORED_STATE = Registry.register(
			BuiltInRegistries.DATA_COMPONENT_TYPE,
			DelicaCraft.id("tank"),
			DataComponentType.<StoredState>builder().persistent(StoredState.CODEC).networkSynchronized(StoredState.STREAM_CODEC).build());

	// Parts the Delica is built from.
	public static final Item RUBBER = registerItem("rubber", 64, Item::new);
	public static final Item WHEEL = registerItem("wheel", 64, Item::new);
	public static final Item AXLE = registerItem("axle", 64, Item::new);
	public static final Item ENGINE = registerItem("engine", 64, Item::new);

	private static Item registerItem(String name, Function<Item.Properties, Item> factory) {
		return registerItem(name, 1, factory);
	}

	private static Item registerItem(String name, int stack, Function<Item.Properties, Item> factory) {
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, DelicaCraft.id(name));
		return Registry.register(BuiltInRegistries.ITEM, key, factory.apply(new Item.Properties().setId(key).stacksTo(stack)));
	}

	private ModContent() {
	}

	/** Blows, shots and blasts; not drowning, burning, starving, falling and the like. */
	private static boolean isAttack(DamageSource source) {
		return source.getEntity() != null || source.getDirectEntity() != null
				|| source.is(DamageTypeTags.IS_EXPLOSION) || source.is(DamageTypeTags.IS_PROJECTILE);
	}

	/** Loading this class registers its contents; this adds what has to happen on top. */
	static void register() {
		Nos.register();
		// Whoever sits in a Delica is shielded from attacks; the bodywork takes them instead.
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
			if (entity instanceof Player && entity.getVehicle() instanceof DelicaEntity delica && isAttack(source)) {
				delica.takeHit((ServerLevel) entity.level(), amount);
				return false;
			}
			return true;
		});
		PayloadTypeRegistry.serverboundPlay().register(FireNosPayload.TYPE, FireNosPayload.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(FireNosPayload.TYPE, (payload, context) -> {
			if (context.player().getVehicle() instanceof DelicaEntity delica) {
				delica.fireNos(context.player());
			}
		});

		PayloadTypeRegistry.serverboundPlay().register(HeadlightsPayload.TYPE, HeadlightsPayload.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(HeadlightsPayload.TYPE, (payload, context) -> {
			if (context.player().getVehicle() instanceof DelicaEntity delica) {
				delica.toggleHeadlights(context.player());
			}
		});

		CreativeModeTabEvents.modifyOutputEvent(CreativeModeTabs.TOOLS_AND_UTILITIES)
				.register(output -> {
					output.accept(DELICA_ITEM);
					output.accept(RUBBER);
					output.accept(WHEEL);
					output.accept(AXLE);
					output.accept(ENGINE);
					output.accept(BIOFUEL_BUCKET);
					output.accept(CRUDE_OIL_BUCKET);
					output.accept(GASOLINE_BUCKET);
					output.accept(SNOW_CHAIN);
					output.accept(PotionContents.createItemStack(Items.POTION, Nos.POTION));
					output.accept(PotionContents.createItemStack(Items.POTION, Nos.POTION_II));
					output.accept(PotionContents.createItemStack(Items.POTION, Nos.POTION_PLUS));
				});
	}
}
