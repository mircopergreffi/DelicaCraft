package io.github.mircopergreffi.delicacraft.client;

import io.github.mircopergreffi.delicacraft.DelicaCraft;
import io.github.mircopergreffi.delicacraft.DelicaEntity;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/** Ten fuel cans, where the hunger bar or a horse's hearts would be, for everyone aboard. */
public final class FuelGauge {
	private static final Identifier FULL = DelicaCraft.id("hud/fuel_full");
	private static final Identifier HALF = DelicaCraft.id("hud/fuel_half");
	private static final Identifier EMPTY = DelicaCraft.id("hud/fuel_empty");

	private FuelGauge() {
	}

	static void register() {
		// The gauge takes the hunger bar's place...
		HudElementRegistry.replaceElement(VanillaHudElements.FOOD_BAR, food -> graphics -> {
			if (ridden() == null) {
				food.extractRenderState(graphics);
			}
		});
		// ...but is its own element, so that it also shows in creative mode, which has no hunger bar.
		HudElementRegistry.attachElementAfter(VanillaHudElements.MOUNT_HEALTH, DelicaCraft.id("fuel_gauge"), FuelGauge::draw);
	}

	private static DelicaEntity ridden() {
		var player = Minecraft.getInstance().player;
		return player != null && player.getVehicle() instanceof DelicaEntity delica ? delica : null;
	}

	private static void draw(GuiGraphicsExtractor graphics) {
		DelicaEntity delica = ridden();
		if (delica == null) {
			return;
		}
		int fuel = delica.getFuel();
		int right = graphics.guiWidth() / 2 + 91;
		int y = graphics.guiHeight() - 39;

		// Like hunger, it empties from the left.
		for (int i = 0; i < 10; i++) {
			int x = right - i * 8 - 9;
			Identifier sprite = fuel >= i * 2 + 2 ? FULL : fuel == i * 2 + 1 ? HALF : EMPTY;
			graphics.blitSprite(GuiPipeline.TEXTURED, sprite, x, y, 9, 9);
		}

		// Time left on the NOS, above the gauge.
		if (delica.getNosLevel() > 0) {
			Component left = Component.translatable(delica.getNosLevel() > 1 ? "gui.delicacraft.boost_ii" : "gui.delicacraft.boost",
					(delica.getNosTicks() + 19) / 20);
			var font = Minecraft.getInstance().font;
			graphics.text(font, left, right - font.width(left), y - 11, 0xFF55C8FF, true);
		}
	}
}
