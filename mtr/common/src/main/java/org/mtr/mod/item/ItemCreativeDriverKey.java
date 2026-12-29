package org.mtr.mod.item;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.mtr.mod.data.IGui;

public final class ItemCreativeDriverKey extends ItemDriverKey {

	public ItemCreativeDriverKey(Item.Properties itemSettings) {
		super(itemSettings, true, true, true, IGui.RGB_WHITE);
	}

	@Override
	public boolean isFoil(ItemStack stack) {
		return true;
	}
}
