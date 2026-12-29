package org.mtr.mod.item;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.mtr.core.data.Rail;
import net.minecraft.server.level.ServerPlayer;
import org.mtr.mod.Init;

public class ItemTunnelCreator extends ItemNodeModifierSelectableBlockBase {

	public ItemTunnelCreator(int height, int width, Item.Properties itemSettings) {
		super(false, height, width, itemSettings);
	}

	@Override
	protected void onConnect(Rail rail, ServerPlayer serverPlayerEntity, ItemStack itemStack, int radius, int height) {
		Init.getRailActionModule(serverPlayerEntity.serverLevel(), railActionModule -> railActionModule.markRailForTunnel(rail, serverPlayerEntity, radius, height));
	}
}
