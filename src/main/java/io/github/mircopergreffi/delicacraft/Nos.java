package io.github.mircopergreffi.delicacraft;

import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionContents;

/**
 * Nitrous oxide, brewed as potions. They carry an effect that does nothing to whoever drinks it;
 * it only says how strong and how long the boost is when the potion is fired in a Delica.
 */
public final class Nos {
	public static final Holder<MobEffect> EFFECT = Registry.registerForHolder(
			BuiltInRegistries.MOB_EFFECT,
			DelicaCraft.id("nos"),
			new MobEffect(MobEffectCategory.BENEFICIAL, 0x2FA8FF) {
			});

	/** +100% speed for 15 seconds. */
	public static final Holder<Potion> POTION = register("nos", 15, 0);
	/** +200% speed for 15 seconds, brewed with redstone. */
	public static final Holder<Potion> POTION_II = register("nos_2", 15, 1);
	/** +100% speed for 60 seconds, brewed with glowstone. */
	public static final Holder<Potion> POTION_PLUS = register("nos_plus", 60, 0);

	private Nos() {
	}

	private static Holder<Potion> register(String name, int seconds, int amplifier) {
		return Registry.registerForHolder(BuiltInRegistries.POTION, DelicaCraft.id(name),
				new Potion("delicacraft_" + name, new MobEffectInstance(EFFECT, seconds * 20, amplifier)));
	}

	/** Loading this class registers its contents. */
	static void register() {
	}

	/** The boost a stack gives, or null if it is not a drinkable NOS potion. */
	public static MobEffectInstance boostOf(ItemStack stack) {
		PotionContents contents = stack.is(Items.POTION) ? stack.get(DataComponents.POTION_CONTENTS) : null;
		if (contents != null) {
			for (MobEffectInstance effect : contents.getAllEffects()) {
				if (effect.is(EFFECT)) {
					return effect;
				}
			}
		}
		return null;
	}
}
