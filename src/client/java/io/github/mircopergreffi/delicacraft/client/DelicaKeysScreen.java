package io.github.mircopergreffi.delicacraft.client;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.Util;

/**
 * The mod's own page of key bindings: click a key, then press the new one (Escape unbinds it).
 * The same bindings are in the game's Controls screen, under "DelicaCraft".
 */
public class DelicaKeysScreen extends Screen {
	private static final int ROW = 24;
	private static final int LABEL_WIDTH = 150;

	private final Screen parent;
	private KeyMapping selected;
	private final List<Row> rows = new ArrayList<>();

	public DelicaKeysScreen(Screen parent) {
		super(Component.translatable("gui.delicacraft.keys"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		this.rows.clear();
		int left = this.width / 2 - 155;
		int top = 44;
		for (KeyMapping mapping : DelicaKeys.ALL) {
			Button key = this.addRenderableWidget(Button.builder(Component.empty(), button -> this.selected = mapping)
					.bounds(left + LABEL_WIDTH, top, 100, 20).build());
			Button reset = this.addRenderableWidget(Button.builder(Component.translatable("controls.reset"), button -> {
				mapping.setKey(mapping.getDefaultKey());
				KeyMapping.resetMapping();
			}).bounds(left + LABEL_WIDTH + 104, top, 50, 20).build());
			this.rows.add(new Row(mapping, key, reset, top));
			top += ROW;
		}
		this.addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, button -> this.onClose())
				.bounds(this.width / 2 - 100, this.height - 32, 200, 20).build());
		this.refresh();
	}

	private void refresh() {
		for (Row row : this.rows) {
			MutableComponent key = row.mapping.getTranslatedKeyMessage().copy();
			boolean clash = false;
			for (KeyMapping other : this.minecraft.options.keyMappings) {
				clash |= other != row.mapping && !other.getName().startsWith("key.debug.") && !row.mapping.isUnbound() && row.mapping.same(other);
			}
			if (row.mapping == this.selected) {
				key = Component.literal("> ").append(key.withStyle(ChatFormatting.YELLOW)).append(" <").withStyle(ChatFormatting.YELLOW);
			} else if (clash) {
				key = key.withStyle(ChatFormatting.RED);
			}
			row.key.setMessage(key);
			row.reset.active = !row.mapping.isDefault();
		}
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics) {
		super.extractRenderState(graphics);
		graphics.centeredText(this.font, this.title, this.width / 2, 18, 0xFFFFFFFF);
		for (Row row : this.rows) {
			graphics.text(this.font, Component.translatable(row.mapping.getName()), this.width / 2 - 155, row.y + 6, 0xFFFFFFFF, true);
		}
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (this.selected != null) {
			this.selected.setKey(InputConstants.Type.MOUSE.getOrCreate(event.button()));
			this.selected = null;
			KeyMapping.resetMapping();
			this.refresh();
			return true;
		}
		boolean handled = super.mouseClicked(event, doubleClick);
		this.refresh();
		return handled;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (this.selected == null) {
			return super.keyPressed(event);
		}
		if (event.isEscape()) {
			this.selected.setKey(InputConstants.UNKNOWN);
		} else {
			InputConstants.Key key = InputConstants.getKey(event);
			if (key.equals(InputConstants.UNKNOWN)) {
				return true;
			}
			this.selected.setKey(key);
		}
		this.selected = null;
		KeyMapping.resetMapping();
		this.refresh();
		return true;
	}

	@Override
	public void onClose() {
		this.minecraft.gui.setScreen(this.parent);
	}

	@Override
	public void removed() {
		this.minecraft.options.save();
	}

	private record Row(KeyMapping mapping, Button key, Button reset, int y) {
	}
}
