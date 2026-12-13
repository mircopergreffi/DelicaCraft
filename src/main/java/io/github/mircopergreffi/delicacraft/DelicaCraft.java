package io.github.mircopergreffi.delicacraft;

import net.fabricmc.api.ModInitializer;
import net.minecraft.resources.Identifier;

public class DelicaCraft implements ModInitializer {
	public static final String MOD_ID = "delicacraft";

	@Override
	public void onInitialize() {
		ModContent.register();
	}

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}
}
