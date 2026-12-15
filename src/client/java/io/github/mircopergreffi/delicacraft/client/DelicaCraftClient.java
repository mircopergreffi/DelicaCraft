package io.github.mircopergreffi.delicacraft.client;

import io.github.mircopergreffi.delicacraft.DelicaCraft;
import io.github.mircopergreffi.delicacraft.DelicaEntity;
import io.github.mircopergreffi.delicacraft.ModContent;
import io.github.mircopergreffi.delicacraft.FireNosPayload;
import io.github.mircopergreffi.delicacraft.HeadlightsPayload;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.core.WritableRegistry;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.client.renderer.entity.EntityRenderers;
import net.minecraft.client.core.registries.BuiltInClientRegistries;

public class DelicaCraftClient implements ClientModInitializer {
	public static final ModelLayerLocation BODY_LAYER = new ModelLayerLocation(DelicaCraft.id("delica"), "body");
	public static final ModelLayerLocation GLASS_LAYER = new ModelLayerLocation(DelicaCraft.id("delica"), "glass");

	public static final ModelLayerLocation WHEEL_LAYER = new ModelLayerLocation(DelicaCraft.id("delica"), "wheels");

	/** Set by the command, so that the keys screen opens once the chat has closed. */
	private static boolean openKeys;

	@Override
	public void onInitializeClient() {
		FuelGauge.register();
		EngineSounds.register();
		DelicaKeys.register();
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> dispatcher.register(
				ClientCommands.literal("delicacraft").then(ClientCommands.literal("keys").executes(context -> {
					openKeys = true;
					return 1;
				}))));
		MenuScreens.register((WritableRegistry<MenuScreens.ScreenConstructor<?, ?>>) BuiltInClientRegistries.MENU_SCREEN, ModContent.DELICA_MENU, DelicaScreen::new);
		ModelLayerRegistry.registerModelLayer(BODY_LAYER, DelicaModelLayers::createBody);
		ModelLayerRegistry.registerModelLayer(GLASS_LAYER, DelicaModelLayers::createGlass);
		ModelLayerRegistry.registerModelLayer(WHEEL_LAYER, DelicaModelLayers::createWheels);
		EntityRenderers.register(BuiltInClientRegistries.ENTITY_RENDERER, ModContent.DELICA, DelicaRenderer::new);

		// Feed the driver's WASD and sprint keys to the vehicle being driven.
		ClientTickEvents.END_CLIENT_TICK.register(minecraft -> {
			LocalPlayer player = minecraft.player;
			if (openKeys && minecraft.gui.screen() == null) {
				openKeys = false;
				minecraft.gui.setScreen(new DelicaKeysScreen(null));
			}
			while (DelicaKeys.HEADLIGHTS.consumeClick()) {
				if (player != null && player.getControlledVehicle() instanceof DelicaEntity) {
					ClientPlayNetworking.send(new HeadlightsPayload());
				}
			}
			while (DelicaKeys.NOS.consumeClick()) {
				if (player != null && player.getControlledVehicle() instanceof DelicaEntity) {
					ClientPlayNetworking.send(new FireNosPayload());
				}
			}
			if (player != null && player.getControlledVehicle() instanceof DelicaEntity delica) {
				delica.setInput(player.input.keyPresses);
				// Say why nothing happens when the throttle is pressed.
				if (player.tickCount % 20 == 0 && delica.getThrottle() != 0 && delica.isStuck(Math.abs(delica.getSpeed()))) {
					player.sendOverlayMessage(Component.translatable("message.delicacraft.stuck"));
				}
			}
		});
	}
}
