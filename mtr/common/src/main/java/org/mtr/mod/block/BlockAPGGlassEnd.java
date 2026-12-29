package org.mtr.mod.block;

import net.minecraft.world.item.Item;
import org.mtr.mod.Items;

import javax.annotation.Nonnull;

public class BlockAPGGlassEnd extends BlockPSDAPGGlassEndBase {

	@Nonnull
	@Override
	public Item asItem() {
		return Items.APG_GLASS_END.get();
	}
}
