package org.mtr.mod.client;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Predicate;

public final class ClientRenderUtil {
	public static final List<UUID> HIDDEN_PLAYERS = new ArrayList<>();

	private ClientRenderUtil() {}

	public static boolean isHolding(@Nullable Player player, Predicate<Item> predicate) {
		return player != null && player.isHolding(stack -> predicate.test(stack.getItem()));
	}
}
