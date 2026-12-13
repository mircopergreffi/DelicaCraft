package io.github.mircopergreffi.delicacraft.client;

import io.github.mircopergreffi.delicacraft.DelicaCraft;
import io.github.mircopergreffi.delicacraft.DelicaEntity;
import io.github.mircopergreffi.delicacraft.ModContent;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.rendering.v1.ModelLayerRegistry;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.EntityRenderers;
import net.minecraft.client.core.registries.BuiltInClientRegistries;

public class DelicaCraftClient implements ClientModInitializer {
	public static final ModelLayerLocation BODY_LAYER = new ModelLayerLocation(DelicaCraft.id("delica"), "body");
	public static final ModelLayerLocation GLASS_LAYER = new ModelLayerLocation(DelicaCraft.id("delica"), "glass");

	public static final ModelLayerLocation WHEEL_LAYER = new ModelLayerLocation(DelicaCraft.id("delica"), "wheels");

	@Override
	public void onInitializeClient() {
		ModelLayerRegistry.registerModelLayer(BODY_LAYER, DelicaModelLayers::createBody);
		ModelLayerRegistry.registerModelLayer(GLASS_LAYER, DelicaModelLayers::createGlass);
		ModelLayerRegistry.registerModelLayer(WHEEL_LAYER, DelicaModelLayers::createWheels);
		EntityRenderers.register(BuiltInClientRegistries.ENTITY_RENDERER, ModContent.DELICA, DelicaRenderer::new);

		// Feed the driver's WASD and sprint keys to the vehicle being driven.
		ClientTickEvents.END_CLIENT_TICK.register(minecraft -> {
			LocalPlayer player = minecraft.player;
			if (player != null && player.getControlledVehicle() instanceof DelicaEntity delica) {
				delica.setInput(player.input.keyPresses);
			}
		});
	}
}
