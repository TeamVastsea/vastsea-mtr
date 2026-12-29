package org.mtr.mod.screen;

import net.minecraft.core.BlockPos;
import org.mtr.mod.packet.PacketNetwork;

import org.mtr.core.data.Depot;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.ChatFormatting;
import org.mtr.mod.render.engine.GraphicsContext;
import org.mtr.mod.InitClient;
import org.mtr.mod.block.BlockDriverKeyDispenser;
import org.mtr.mod.client.IDrawing;
import org.mtr.mod.data.IGui;
import org.mtr.mod.generated.lang.TranslationProvider;
import org.mtr.mod.packet.PacketUpdateKeyDispenserConfig;

public class DriverKeyDispenserScreen extends MTRScreenBase implements IGui {

	private final MtrCheckbox checkBoxDispenseBasicDriverKey;
	private final MtrCheckbox checkBoxDispenseAdvancedDriverKey;
	private final MtrCheckbox checkBoxDispenseGuardKey;
	private final ValidatedEditBox textFieldTimeoutHours;
	private final ValidatedEditBox textFieldTimeoutMinutes;
	private final BlockPos blockPos;
	private final long timeout;

	private static final int TEXT_FIELD_SIZE = 60;

	public DriverKeyDispenserScreen(BlockPos blockPos, BlockDriverKeyDispenser.BlockEntity blockEntity) {
		super();
		this.blockPos = blockPos;
		timeout = blockEntity.getTimeout();

		checkBoxDispenseBasicDriverKey = new MtrCheckbox(0, 0, 0, SQUARE_SIZE, true, checked -> {
		});
		checkBoxDispenseBasicDriverKey.setMessage(TranslationProvider.ITEM_MTR_BASIC_DRIVER_KEY.getText());
		checkBoxDispenseBasicDriverKey.setChecked(blockEntity.getDispenseBasicDriverKey());

		checkBoxDispenseAdvancedDriverKey = new MtrCheckbox(0, 0, 0, SQUARE_SIZE, true, checked -> {
		});
		checkBoxDispenseAdvancedDriverKey.setMessage(TranslationProvider.ITEM_MTR_ADVANCED_DRIVER_KEY.getText());
		checkBoxDispenseAdvancedDriverKey.setChecked(blockEntity.getDispenseAdvancedDriverKey());

		checkBoxDispenseGuardKey = new MtrCheckbox(0, 0, 0, SQUARE_SIZE, true, checked -> {
		});
		checkBoxDispenseGuardKey.setMessage(TranslationProvider.ITEM_MTR_GUARD_KEY.getText());
		checkBoxDispenseGuardKey.setChecked(blockEntity.getDispenseGuardKey());

		textFieldTimeoutHours = new ValidatedEditBox(0, 0, 0, SQUARE_SIZE, 4, ValidatedEditBox.TextCase.DEFAULT, "\\D", "1");
		textFieldTimeoutMinutes = new ValidatedEditBox(0, 0, 0, SQUARE_SIZE, 2, ValidatedEditBox.TextCase.DEFAULT, "\\D", "0");
	}

	@Override
	protected void init() {
		super.init();

		IDrawing.setPositionAndWidth(checkBoxDispenseBasicDriverKey, SQUARE_SIZE, SQUARE_SIZE * 2, width - SQUARE_SIZE * 2);
		IDrawing.setPositionAndWidth(checkBoxDispenseAdvancedDriverKey, SQUARE_SIZE, SQUARE_SIZE * 3, width - SQUARE_SIZE * 2);
		IDrawing.setPositionAndWidth(checkBoxDispenseGuardKey, SQUARE_SIZE, SQUARE_SIZE * 4, width - SQUARE_SIZE * 2);
		IDrawing.setPositionAndWidth(textFieldTimeoutHours, SQUARE_SIZE + TEXT_FIELD_PADDING / 2, SQUARE_SIZE * 6 + TEXT_FIELD_PADDING / 2, TEXT_FIELD_SIZE - TEXT_FIELD_PADDING);
		textFieldTimeoutHours.setValue(String.valueOf(timeout / Depot.MILLIS_PER_HOUR));
		IDrawing.setPositionAndWidth(textFieldTimeoutMinutes, SQUARE_SIZE + TEXT_FIELD_PADDING / 2, SQUARE_SIZE * 7 + TEXT_FIELD_PADDING * 3 / 2, TEXT_FIELD_SIZE - TEXT_FIELD_PADDING);
		textFieldTimeoutMinutes.setValue(String.valueOf((timeout % Depot.MILLIS_PER_HOUR) / 60 / Depot.MILLIS_PER_SECOND));

		addRenderableWidget(checkBoxDispenseBasicDriverKey);
		addRenderableWidget(checkBoxDispenseAdvancedDriverKey);
		addRenderableWidget(checkBoxDispenseGuardKey);
		addRenderableWidget(textFieldTimeoutHours);
		addRenderableWidget(textFieldTimeoutMinutes);
	}

	@Override
	public void tick() {
		super.tick();
		textFieldTimeoutHours.tick();
		textFieldTimeoutMinutes.tick();
	}

	@Override
	public void render(GraphicsContext graphicsHolder, int mouseX, int mouseY, float delta) {
		renderBackground(graphicsHolder);
		super.render(graphicsHolder, mouseX, mouseY, delta);

		final Depot depot = InitClient.findDepot(blockPos);
		graphicsHolder.drawText(depot == null ? TranslationProvider.GUI_MTR_DRIVING_KEYS_DEPOT_NOT_FOUND.getMutableText().withStyle(ChatFormatting.RED) : TranslationProvider.GUI_MTR_DRIVING_KEYS_FOR_DEPOT.getMutableText(depot.getName()), SQUARE_SIZE, SQUARE_SIZE + TEXT_PADDING, ARGB_WHITE, false, GraphicsContext.getDefaultLight());
		graphicsHolder.drawText(TranslationProvider.GUI_MTR_DRIVER_KEY_TIMEOUT.getMutableText(), SQUARE_SIZE, SQUARE_SIZE * 5 + TEXT_PADDING, ARGB_WHITE, false, GraphicsContext.getDefaultLight());
		graphicsHolder.drawText(TranslationProvider.GUI_MTR_HOURS.getMutableText(""), SQUARE_SIZE + TEXT_FIELD_SIZE, SQUARE_SIZE * 6 + TEXT_FIELD_PADDING / 2 + TEXT_PADDING, ARGB_WHITE, false, GraphicsContext.getDefaultLight());
		graphicsHolder.drawText(TranslationProvider.GUI_MTR_MINUTES.getMutableText(""), SQUARE_SIZE + TEXT_FIELD_SIZE, SQUARE_SIZE * 7 + TEXT_FIELD_PADDING * 3 / 2 + TEXT_PADDING, ARGB_WHITE, false, GraphicsContext.getDefaultLight());
	}

	@Override
	public void onClose() {
		long newTimeout = Depot.MILLIS_PER_HOUR;
		try {
			newTimeout = Long.parseLong(textFieldTimeoutHours.getValue()) * Depot.MILLIS_PER_HOUR + Long.parseLong(textFieldTimeoutMinutes.getValue()) * 60 * Depot.MILLIS_PER_SECOND;
		} catch (Exception ignored) {
		}
		PacketNetwork.Client.sendPacketToServer(new PacketUpdateKeyDispenserConfig(
				blockPos,
				checkBoxDispenseBasicDriverKey.selected(),
				checkBoxDispenseAdvancedDriverKey.selected(),
				checkBoxDispenseGuardKey.selected(),
				newTimeout
		));
		super.onClose();
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
