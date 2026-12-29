package org.mtr.mod.screen;

import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.MutableComponent;
import org.mtr.mod.packet.PacketNetwork;

import org.mtr.mod.render.engine.GraphicsContext;
import org.mtr.mod.InitClient;
import org.mtr.mod.block.BlockLiftTrackFloor;
import org.mtr.mod.client.IDrawing;
import org.mtr.mod.data.IGui;
import org.mtr.mod.generated.lang.TranslationProvider;
import org.mtr.mod.packet.PacketUpdateLiftTrackFloorConfig;

public class LiftTrackFloorScreen extends MTRScreenBase implements IGui {

	private final ValidatedEditBox textFieldFloorNumber;
	private final ValidatedEditBox textFieldFloorDescription;
	private final MtrCheckbox checkboxShouldDing;

	private final BlockPos blockPos;
	private final String initialFloorNumber;
	private final String initialFloorDescription;
	private final boolean initialShouldDing;
	private final int textWidth;
	private static final MutableComponent TEXT_FLOOR_NUMBER = TranslationProvider.GUI_MTR_LIFT_FLOOR_NUMBER.getMutableText();
	private static final MutableComponent TEXT_FLOOR_DESCRIPTION = TranslationProvider.GUI_MTR_LIFT_FLOOR_DESCRIPTION.getMutableText();
	private static final int TEXT_FIELD_WIDTH = 240;

	public LiftTrackFloorScreen(BlockPos blockPos, BlockLiftTrackFloor.BlockEntity blockEntity) {
		super();
		this.blockPos = blockPos;

		textFieldFloorNumber = new ValidatedEditBox(0, 0, 0, SQUARE_SIZE, 8, ValidatedEditBox.TextCase.DEFAULT, null, "1");
		textFieldFloorDescription = new ValidatedEditBox(0, 0, 0, SQUARE_SIZE, 256, ValidatedEditBox.TextCase.DEFAULT, null, "Concourse");
		checkboxShouldDing = new MtrCheckbox(0, 0, 0, SQUARE_SIZE, true, checked -> {
		});
		checkboxShouldDing.setMessage(TranslationProvider.GUI_MTR_LIFT_SHOULD_DING.getText());

		final ClientLevel clientWorld = Minecraft.getInstance().level;
		if (clientWorld == null) {
			initialFloorNumber = "1";
			initialFloorDescription = "";
			initialShouldDing = false;
		} else {
			initialFloorNumber = blockEntity.getFloorNumber();
			initialFloorDescription = blockEntity.getFloorDescription();
			initialShouldDing = blockEntity.getShouldDing();
		}

		textWidth = Math.max(GraphicsContext.getTextWidth(TEXT_FLOOR_NUMBER), GraphicsContext.getTextWidth(TEXT_FLOOR_DESCRIPTION));
	}

	@Override
	protected void init() {
		super.init();

		final int startX = (width - textWidth - TEXT_PADDING - TEXT_FIELD_WIDTH) / 2;
		final int startY = (height - SQUARE_SIZE * 3 - TEXT_FIELD_PADDING * 2) / 2;
		IDrawing.setPositionAndWidth(textFieldFloorNumber, startX + textWidth + TEXT_PADDING + TEXT_FIELD_PADDING / 2, startY + TEXT_FIELD_PADDING / 2, TEXT_FIELD_WIDTH - TEXT_FIELD_PADDING);
		IDrawing.setPositionAndWidth(textFieldFloorDescription, startX + textWidth + TEXT_PADDING + TEXT_FIELD_PADDING / 2, startY + SQUARE_SIZE + TEXT_FIELD_PADDING * 3 / 2, TEXT_FIELD_WIDTH - TEXT_FIELD_PADDING);
		IDrawing.setPositionAndWidth(checkboxShouldDing, startX, startY + SQUARE_SIZE * 2 + TEXT_FIELD_PADDING * 2, TEXT_FIELD_WIDTH);

		textFieldFloorNumber.setValue(initialFloorNumber);
		textFieldFloorDescription.setValue(initialFloorDescription);
		checkboxShouldDing.setChecked(initialShouldDing);

		addRenderableWidget(textFieldFloorNumber);
		addRenderableWidget(textFieldFloorDescription);
//		addRenderableWidget(checkboxShouldDing);
	}

	@Override
	public void tick() {
		textFieldFloorNumber.tick();
		textFieldFloorDescription.tick();
	}

	@Override
	public void render(GraphicsContext graphicsHolder, int mouseX, int mouseY, float delta) {
		renderBackground(graphicsHolder);
		final int startX = (width - textWidth - TEXT_PADDING - TEXT_FIELD_WIDTH) / 2;
		final int startY = (height - SQUARE_SIZE * 3 - TEXT_FIELD_PADDING * 2) / 2;
		graphicsHolder.drawText(TEXT_FLOOR_NUMBER, startX, startY + TEXT_FIELD_PADDING / 2 + TEXT_PADDING, ARGB_WHITE, false, GraphicsContext.getDefaultLight());
		graphicsHolder.drawText(TEXT_FLOOR_DESCRIPTION, startX, startY + SQUARE_SIZE + TEXT_FIELD_PADDING * 3 / 2 + TEXT_PADDING, ARGB_WHITE, false, GraphicsContext.getDefaultLight());
		super.render(graphicsHolder, mouseX, mouseY, delta);
	}

	@Override
	public void onClose() {
		PacketNetwork.Client.sendPacketToServer(new PacketUpdateLiftTrackFloorConfig(blockPos, textFieldFloorNumber.getValue(), textFieldFloorDescription.getValue(), checkboxShouldDing.selected()));
		super.onClose();
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
