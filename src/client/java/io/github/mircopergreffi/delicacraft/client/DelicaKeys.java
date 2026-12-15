package io.github.mircopergreffi.delicacraft.client;

import com.mojang.blaze3d.platform.InputConstants;
import io.github.mircopergreffi.delicacraft.DelicaCraft;
import java.util.List;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;

/**
 * Every key the mod adds. The keys screen lists whatever is here, so a new key only needs to be
 * added to {@link #ALL} (and given a name in the language files) to be rebindable.
 */
public final class DelicaKeys {
	private static final KeyMapping.Category CATEGORY = KeyMapping.Category.register(DelicaCraft.id("delica"));

	public static final KeyMapping NOS = new KeyMapping("key.delicacraft.nos", InputConstants.KEY_N, CATEGORY);
	public static final KeyMapping HEADLIGHTS = new KeyMapping("key.delicacraft.headlights", InputConstants.KEY_H, CATEGORY);

	public static final List<KeyMapping> ALL = List.of(HEADLIGHTS, NOS);

	private DelicaKeys() {
	}

	static void register() {
		ALL.forEach(KeyMappingHelper::registerKeyMapping);
	}
}
