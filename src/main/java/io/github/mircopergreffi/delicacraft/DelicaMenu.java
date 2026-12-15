package io.github.mircopergreffi.delicacraft;

import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/** The Delica's inventory: three rows of luggage, a slot for NOS, and the player's own items. */
public class DelicaMenu extends AbstractContainerMenu {
	public static final int NOS_SLOT = DelicaEntity.CARGO_SLOTS;
	private static final int PLAYER_START = NOS_SLOT + 1;

	// Slot positions, which the screen's background is drawn around.
	public static final int NOS_Y = 76;
	public static final int INVENTORY_Y = 110;
	/** Where the vanilla layout puts the hotbar below the inventory. */
	public static final int HOTBAR_Y = INVENTORY_Y + 58;

	private final Container cargo;

	/** For the client, which is sent the contents afterwards. */
	public DelicaMenu(int id, Inventory inventory) {
		this(id, inventory, new SimpleContainer(DelicaEntity.CARGO_SLOTS), new SimpleContainer(1));
	}

	public DelicaMenu(int id, Inventory inventory, Container cargo, Container nos) {
		super(ModContent.DELICA_MENU, id);
		this.cargo = cargo;

		for (int row = 0; row < 3; row++) {
			for (int column = 0; column < 9; column++) {
				this.addSlot(new Slot(cargo, column + row * 9, 8 + column * 18, 18 + row * 18, Slot.Section.CONTAINER) {
					// The luggage travels inside the item when the vehicle is broken, so nothing that
					// holds items of its own this way may go in: shulker boxes and other Delicas.
					@Override
					public boolean mayPlace(ItemStack stack) {
						return stack.getItem().canFitInsideContainerItems();
					}
				});
			}
		}
		this.addSlot(new Slot(nos, 0, 8, NOS_Y, Slot.Section.FUEL) {
			@Override
			public boolean mayPlace(ItemStack stack) {
				return Nos.boostOf(stack) != null;
			}

			@Override
			public int getMaxStackSize() {
				return 1;
			}
		});
		this.addStandardInventorySlots(inventory, 8, INVENTORY_Y);
	}

	@Override
	public boolean stillValid(Player player) {
		return this.cargo.stillValid(player);
	}

	/** Shift-click: out of the vehicle to the player, or in, with NOS going to its own slot first. */
	@Override
	public ItemStack quickMoveStack(Player player, int index) {
		Slot slot = this.slots.get(index);
		if (!slot.hasItem()) {
			return ItemStack.EMPTY;
		}
		ItemStack stack = slot.getItem();
		ItemStack original = stack.copy();
		boolean moved = index < PLAYER_START
				? this.moveItemStackTo(stack, PLAYER_START, this.slots.size(), true)
				: this.moveItemStackTo(stack, NOS_SLOT, PLAYER_START, false)
						|| this.moveItemStackTo(stack, 0, NOS_SLOT, false);
		if (!moved) {
			return ItemStack.EMPTY;
		}
		if (stack.isEmpty()) {
			slot.setByPlayer(ItemStack.EMPTY);
		} else {
			slot.setChanged();
		}
		return original;
	}
}
