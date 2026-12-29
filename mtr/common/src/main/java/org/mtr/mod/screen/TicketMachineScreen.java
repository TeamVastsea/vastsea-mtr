package org.mtr.mod.screen;

import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.MutableComponent;
import org.mtr.mod.packet.PacketNetwork;

import org.mtr.mod.render.engine.GraphicsContext;
import org.mtr.mod.InitClient;
import org.mtr.mod.client.IDrawing;
import org.mtr.mod.data.IGui;
import org.mtr.mod.generated.lang.TranslationProvider;
import org.mtr.mod.packet.PacketAddBalance;

public class TicketMachineScreen extends MTRScreenBase implements IGui {

	private final MtrButton[] buttons = new MtrButton[BUTTON_COUNT];
	private final MutableComponent balanceText;

	private static final int BUTTON_COUNT = 10;
	private static final int BUTTON_WIDTH = 80;

	public TicketMachineScreen(int balance) {
		super();

		for (int i = 0; i < BUTTON_COUNT; i++) {
			final int index = i;
			buttons[i] = new MtrButton(0, 0, 0, SQUARE_SIZE, TranslationProvider.GUI_MTR_ADD_VALUE.getMutableText(), button -> {
				PacketNetwork.Client.sendPacketToServer(new PacketAddBalance(index));
				net.minecraft.client.Minecraft.getInstance().setScreen(null);
			});
		}

		balanceText = TranslationProvider.GUI_MTR_BALANCE.getMutableText(balance);
	}

	@Override
	protected void init() {
		super.init();

		for (int i = 0; i < BUTTON_COUNT; i++) {
			IDrawing.setPositionAndWidth(buttons[i], width - BUTTON_WIDTH, SQUARE_SIZE * (i + 1), BUTTON_WIDTH - TEXT_FIELD_PADDING);
		}

		for (final MtrButton button : buttons) {
			addRenderableWidget(button);
		}
	}

	@Override
	public void tick() {
		final int emeraldCount = getEmeraldCount();
		for (int i = 0; i < BUTTON_COUNT; i++) {
			buttons[i].active = emeraldCount >= Math.pow(2, i);
		}
	}

	@Override
	public void render(GraphicsContext graphicsHolder, int mouseX, int mouseY, float delta) {
		renderBackground(graphicsHolder);
		final MutableComponent emeraldsText = TranslationProvider.GUI_MTR_EMERALDS.getMutableText(getEmeraldCount());
		graphicsHolder.drawText(balanceText, TEXT_PADDING, TEXT_PADDING, ARGB_WHITE, false, GraphicsContext.getDefaultLight());
		graphicsHolder.drawText(emeraldsText, width - TEXT_PADDING - GraphicsContext.getTextWidth(emeraldsText), TEXT_PADDING, ARGB_WHITE, false, GraphicsContext.getDefaultLight());

		for (int i = 0; i < BUTTON_COUNT; i++) {
			graphicsHolder.drawText(TranslationProvider.GUI_MTR_ADD_BALANCE_FOR_EMERALDS.getMutableText(PacketAddBalance.getAddAmount(i), (int) Math.pow(2, i)), TEXT_PADDING, (i + 1) * SQUARE_SIZE + TEXT_PADDING, ARGB_WHITE, false, GraphicsContext.getDefaultLight());
		}

		super.render(graphicsHolder, mouseX, mouseY, delta);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	private int getEmeraldCount() {
		final LocalPlayer clientPlayerEntity = Minecraft.getInstance().player;
		final Inventory playerInventory = clientPlayerEntity == null ? null : clientPlayerEntity.getInventory();
		return playerInventory == null ? 0 : playerInventory.countItem(net.minecraft.world.item.Items.EMERALD);
	}
}
