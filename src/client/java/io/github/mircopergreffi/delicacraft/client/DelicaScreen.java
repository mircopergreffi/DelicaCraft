package io.github.mircopergreffi.delicacraft.client;

import io.github.mircopergreffi.delicacraft.DelicaCraft;
import io.github.mircopergreffi.delicacraft.DelicaEntity;
import io.github.mircopergreffi.delicacraft.DelicaMenu;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;

public class DelicaScreen extends AbstractContainerScreen<DelicaMenu> {
	private static final Identifier BACKGROUND = DelicaCraft.id("textures/gui/container/delica.png");

	public DelicaScreen(DelicaMenu menu, Inventory inventory, Component title) {
		super(menu, inventory, title, 176, DelicaMenu.HOTBAR_Y + 24);
		this.inventoryLabelY = DelicaMenu.INVENTORY_Y - 11;
	}

	@Override
	protected void init() {
		super.init();
		this.addRenderableWidget(Button.builder(Component.translatable("gui.delicacraft.keys"),
						button -> this.minecraft.gui.setScreen(new DelicaKeysScreen(this)))
				.bounds(this.leftPos + this.imageWidth + 6, this.topPos, 90, 20).build());
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor graphics) {
		super.extractBackground(graphics);
		graphics.blit(GuiPipeline.TEXTURED, BACKGROUND, (this.width - this.imageWidth) / 2, (this.height - this.imageHeight) / 2,
				0.0F, 0.0F, this.imageWidth, this.imageHeight, 256, 256);
	}

	@Override
	protected void extractLabels(GuiGraphicsExtractor graphics) {
		super.extractLabels(graphics);
		graphics.text(this.font, Component.translatable("gui.delicacraft.nos", DelicaKeys.NOS.getTranslatedKeyMessage()),
				30, DelicaMenu.NOS_Y + 4, 0xFF404040, false);

		// The vehicle's condition, opposite the title.
		if (Minecraft.getInstance().player.getVehicle() instanceof DelicaEntity delica) {
			int percent = delica.getConditionPercent();
			Component condition = Component.translatable("message.delicacraft.condition", percent);
			graphics.text(this.font, condition, this.imageWidth - 8 - this.font.width(condition), this.titleLabelY,
					percent <= 25 ? 0xFFB02020 : 0xFF404040, false);
		}
	}
}
