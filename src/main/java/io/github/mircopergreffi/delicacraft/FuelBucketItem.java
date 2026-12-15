package io.github.mircopergreffi.delicacraft;

import net.minecraft.world.item.Item;

/** A bucket of fuel, to be poured into a Delica by using it on the vehicle. */
public class FuelBucketItem extends Item {
	private final int fuel;

	public FuelBucketItem(Properties properties, int fuel) {
		super(properties);
		this.fuel = fuel;
	}

	/** How many half tanks one bucket adds. */
	public int getFuel() {
		return this.fuel;
	}
}
