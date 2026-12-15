package io.github.mircopergreffi.delicacraft.client;

import io.github.mircopergreffi.delicacraft.DelicaCraft;
import io.github.mircopergreffi.delicacraft.DelicaEntity;
import io.github.mircopergreffi.delicacraft.DelicaGearbox;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;

/**
 * Plays the engine of every Delica in sight. Each one has its loops running all at once, outside
 * and cabin versions, and only their volumes and pitches change: whoever sits in the vehicle
 * hears the muffled set, quieter, and everyone else the full one, from where the vehicle is.
 */
public final class EngineSounds {
	private static final float OUTSIDE_VOLUME = 1.0F;
	private static final float CABIN_VOLUME = 0.35F;
	/** Ticks for the engine to fade in when it starts and out when it stops. */
	private static final int FADE_TICKS = 10;

	private static final Map<DelicaEntity, Engine> ENGINES = new HashMap<>();

	private EngineSounds() {
	}

	static void register() {
		ClientTickEvents.END_CLIENT_TICK.register(EngineSounds::tick);
	}

	private static void tick(Minecraft minecraft) {
		if (minecraft.level == null) {
			ENGINES.clear();
			return;
		}
		if (minecraft.isPaused()) {
			return;
		}
		for (Entity entity : minecraft.level.entitiesForRendering()) {
			if (entity instanceof DelicaEntity delica && delica.isEngineRunning()) {
				ENGINES.computeIfAbsent(delica, Engine::new);
			}
		}
		ENGINES.values().removeIf(engine -> !engine.tick(minecraft));
	}

	/** The engine sound of one Delica, or null while it is silent. */
	public static Engine of(DelicaEntity delica) {
		return ENGINES.get(delica);
	}

	public static final class Engine {
		private final DelicaEntity delica;
		private final DelicaGearbox gearbox = new DelicaGearbox();
		private final List<Loop> loops = new ArrayList<>();
		private double x;
		private double z;
		private float level;
		private float load;
		private boolean aboard;

		private Engine(DelicaEntity delica) {
			this.delica = delica;
			this.x = delica.getX();
			this.z = delica.getZ();
		}

		public DelicaGearbox gearbox() {
			return this.gearbox;
		}

		/** Whether the player hearing it is inside. */
		public boolean isAboard() {
			return this.aboard;
		}

		/** The loops being played, outside and cabin ones. */
		public List<? extends SoundInstance> sounds() {
			return this.loops;
		}

		/** Moves the engine on by a tick; false once it has nothing left to play. */
		private boolean tick(Minecraft minecraft) {
			boolean running = !this.delica.isRemoved() && this.delica.level() == minecraft.level
					&& this.delica.isEngineRunning();
			this.level = Math.clamp(this.level + (running ? 1.0F : -1.0F) / FADE_TICKS, 0.0F, 1.0F);

			// Judged from the movement, which works whoever is driving.
			double moved = Math.hypot(this.delica.getX() - this.x, this.delica.getZ() - this.z);
			this.x = this.delica.getX();
			this.z = this.delica.getZ();
			if (moved > 10.0) {
				moved = 0.0; // a teleport
			}
			boolean throttle = this.delica.getThrottle() != 0;
			this.gearbox.tick(moved, throttle, this.delica.isSprinting(),
					this.delica.isStuck(moved));
			// The engine is louder when it is working.
			this.load += Math.clamp((throttle && !this.gearbox.isShifting() ? 1.0F : 0.65F) - this.load, -0.12F, 0.12F);

			this.aboard = minecraft.player != null && minecraft.player.getVehicle() == this.delica;

			if (this.level <= 0.0F) {
				this.loops.forEach(Loop::end);
				return false;
			}
			if (this.loops.isEmpty()) {
				for (DelicaGearbox.Layer layer : DelicaGearbox.Layer.values()) {
					this.loops.add(new Loop(this, layer, false));
					this.loops.add(new Loop(this, layer, true));
				}
			}
			// Starts them, and starts them again if something stopped all sounds.
			for (Loop loop : this.loops) {
				loop.follow();
				if (!minecraft.getSoundManager().isActive(loop)) {
					minecraft.getSoundManager().play(loop);
				}
			}
			return true;
		}
	}

	private static final class Loop extends AbstractTickableSoundInstance {
		private final Engine engine;
		private final DelicaGearbox.Layer layer;
		private final boolean cabin;

		private Loop(Engine engine, DelicaGearbox.Layer layer, boolean cabin) {
			super(SoundEvent.createVariableRangeEvent(
							DelicaCraft.id("engine." + layer.id() + (cabin ? "_cabin" : ""))),
					SoundSource.NEUTRAL, SoundInstance.createUnseededRandom());
			this.engine = engine;
			this.layer = layer;
			this.cabin = cabin;
			this.looping = true;
			this.delay = 0;
			this.volume = 0.0F;
			// The cabin one is all around the listener; the outside one comes from the vehicle.
			this.relative = cabin;
			this.attenuation = cabin ? SoundInstance.Attenuation.NONE : SoundInstance.Attenuation.LINEAR;
		}

		private void follow() {
			float rpm = this.engine.gearbox.rpm();
			float heard = this.cabin == this.engine.aboard ? (this.cabin ? CABIN_VOLUME : OUTSIDE_VOLUME) : 0.0F;
			this.volume = heard * this.engine.level * this.engine.load * this.layer.weight(rpm);
			this.pitch = this.layer.pitch(rpm);
			if (!this.cabin) {
				this.x = this.engine.delica.getX();
				this.y = this.engine.delica.getY() + 0.8;
				this.z = this.engine.delica.getZ();
			}
		}

		private void end() {
			this.stop();
		}

		@Override
		public boolean canStartSilent() {
			return true;
		}

		@Override
		public void tick() {
			// Everything is set by the engine, once a tick.
		}
	}
}
