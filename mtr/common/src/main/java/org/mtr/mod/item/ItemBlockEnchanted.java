package org.mtr.mod.item;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.BlockItem;

public class ItemBlockEnchanted extends BlockItem {

	public ItemBlockEnchanted(Block block, Item.Properties itemSettings) {
		super(block, itemSettings);
	}

	@Override
	public boolean isFoil(ItemStack stack) {
		return true;
	}
}
