package org.mtr.mod.block;

import net.minecraft.world.item.Item;
import org.mtr.mod.Items;

import javax.annotation.Nonnull;

public class BlockPSDGlass extends BlockPSDAPGGlassBase {

	private final int style;

	public BlockPSDGlass(int style) {
		super();
		this.style = style;
	}

	@Nonnull
	@Override
	public Item asItem() {
		return style == 0 ? Items.PSD_GLASS_1.get() : Items.PSD_GLASS_2.get();
	}
}
