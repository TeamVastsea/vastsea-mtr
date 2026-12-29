package org.mtr.mod.screen;

import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import org.mtr.mod.render.engine.GuiBatch;
import org.mtr.mod.render.engine.GraphicsContext;
import net.minecraft.client.gui.screens.Screen;
import org.mtr.mod.packet.PacketNetwork;

import org.mtr.core.data.Lift;
import org.mtr.core.operation.UpdateDataRequest;
import org.mtr.core.tool.Angle;
import org.mtr.mod.InitClient;
import org.mtr.mod.client.IDrawing;
import org.mtr.mod.client.MinecraftClientData;
import org.mtr.mod.data.IGui;
import org.mtr.mod.generated.lang.TranslationProvider;
import org.mtr.mod.packet.PacketUpdateData;
import org.mtr.mod.render.RenderLifts;

public class LiftCustomizationScreen extends MTRScreenBase implements IGui {

	private Direction liftDirection;

	private final Lift lift;
	private final MtrButton buttonHeightMinus;
	private final MtrButton buttonHeightAdd;
	private final MtrButton buttonWidthMinus;
	private final MtrButton buttonWidthAdd;
	private final MtrButton buttonDepthMinus;
	private final MtrButton buttonDepthAdd;
	private final MtrButton buttonOffsetXMinus;
	private final MtrButton buttonOffsetXAdd;
	private final MtrButton buttonOffsetYMinus;
	private final MtrButton buttonOffsetYAdd;
	private final MtrButton buttonOffsetZMinus;
	private final MtrButton buttonOffsetZAdd;
	private final MtrCheckbox buttonIsDoubleSided;
	private final MtrButton buttonLiftStyle;
	private final MtrButton buttonRotateAnticlockwise;
	private final MtrButton buttonRotateClockwise;
	private final int width1;
	private final int width2;

	private static final int MIN_DIMENSION = 2;
	private static final int MAX_DIMENSION = 16;
	private static final int MAX_OFFSET = 16;

	public LiftCustomizationScreen(Lift lift) {
		super();
		this.lift = lift;
		liftDirection = Direction.fromYRot(lift.getAngle().angleDegrees);

		buttonHeightMinus = new MtrButton(0, 0, 0, SQUARE_SIZE, Component.literal("-"), button -> {
			lift.setDimensions(Math.max(MIN_DIMENSION, lift.getHeight() - 0.5), lift.getWidth(), lift.getDepth(), lift.getOffsetX(), lift.getOffsetY(), lift.getOffsetZ());
			updateControls(true);
		});
		buttonHeightAdd = new MtrButton(0, 0, 0, SQUARE_SIZE, Component.literal("+"), button -> {
			lift.setDimensions(Math.min(MAX_DIMENSION, lift.getHeight() + 0.5), lift.getWidth(), lift.getDepth(), lift.getOffsetX(), lift.getOffsetY(), lift.getOffsetZ());
			updateControls(true);
		});
		buttonWidthMinus = new MtrButton(0, 0, 0, SQUARE_SIZE, Component.literal("-"), button -> {
			lift.setDimensions(lift.getHeight(), Math.max(MIN_DIMENSION, lift.getWidth() - 1), lift.getDepth(), lift.getOffsetX(), lift.getOffsetY(), lift.getOffsetZ());
			updateControls(true);
		});
		buttonWidthAdd = new MtrButton(0, 0, 0, SQUARE_SIZE, Component.literal("+"), button -> {
			lift.setDimensions(lift.getHeight(), Math.min(MAX_DIMENSION, lift.getWidth() + 1), lift.getDepth(), lift.getOffsetX(), lift.getOffsetY(), lift.getOffsetZ());
			updateControls(true);
		});
		buttonDepthMinus = new MtrButton(0, 0, 0, SQUARE_SIZE, Component.literal("-"), button -> {
			lift.setDimensions(lift.getHeight(), lift.getWidth(), Math.max(MIN_DIMENSION, lift.getDepth() - 1), lift.getOffsetX(), lift.getOffsetY(), lift.getOffsetZ());
			updateControls(true);
		});
		buttonDepthAdd = new MtrButton(0, 0, 0, SQUARE_SIZE, Component.literal("+"), button -> {
			lift.setDimensions(lift.getHeight(), lift.getWidth(), Math.min(MAX_DIMENSION, lift.getDepth() + 1), lift.getOffsetX(), lift.getOffsetY(), lift.getOffsetZ());
			updateControls(true);
		});
		buttonOffsetXMinus = new MtrButton(0, 0, 0, SQUARE_SIZE, Component.literal("-"), button -> {
			lift.setDimensions(lift.getHeight(), lift.getWidth(), lift.getDepth(), Math.max(-MAX_OFFSET, lift.getOffsetX() - 0.5), lift.getOffsetY(), lift.getOffsetZ());
			updateControls(true);
		});
		buttonOffsetXAdd = new MtrButton(0, 0, 0, SQUARE_SIZE, Component.literal("+"), button -> {
			lift.setDimensions(lift.getHeight(), lift.getWidth(), lift.getDepth(), Math.min(MAX_OFFSET, lift.getOffsetX() + 0.5), lift.getOffsetY(), lift.getOffsetZ());
			updateControls(true);
		});
		buttonOffsetYMinus = new MtrButton(0, 0, 0, SQUARE_SIZE, Component.literal("-"), button -> {
			lift.setDimensions(lift.getHeight(), lift.getWidth(), lift.getDepth(), lift.getOffsetX(), Math.max(-MAX_OFFSET, lift.getOffsetY() - 1), lift.getOffsetZ());
			updateControls(true);
		});
		buttonOffsetYAdd = new MtrButton(0, 0, 0, SQUARE_SIZE, Component.literal("+"), button -> {
			lift.setDimensions(lift.getHeight(), lift.getWidth(), lift.getDepth(), lift.getOffsetX(), Math.min(MAX_OFFSET, lift.getOffsetY() + 1), lift.getOffsetZ());
			updateControls(true);
		});
		buttonOffsetZMinus = new MtrButton(0, 0, 0, SQUARE_SIZE, Component.literal("-"), button -> {
			lift.setDimensions(lift.getHeight(), lift.getWidth(), lift.getDepth(), lift.getOffsetX(), lift.getOffsetY(), Math.max(-MAX_OFFSET, lift.getOffsetZ() - 0.5));
			updateControls(true);
		});
		buttonOffsetZAdd = new MtrButton(0, 0, 0, SQUARE_SIZE, Component.literal("+"), button -> {
			lift.setDimensions(lift.getHeight(), lift.getWidth(), lift.getDepth(), lift.getOffsetX(), lift.getOffsetY(), Math.min(MAX_OFFSET, lift.getOffsetZ() + 0.5));
			updateControls(true);
		});

		final MutableComponent doubleSidedText = TranslationProvider.GUI_MTR_LIFT_IS_DOUBLE_SIDED.getMutableText();
		final MutableComponent rotateAnticlockwiseText = TranslationProvider.GUI_MTR_ROTATE_ANTICLOCKWISE.getMutableText();
		final MutableComponent rotateClockwiseText = TranslationProvider.GUI_MTR_ROTATE_CLOCKWISE.getMutableText();
		buttonIsDoubleSided = new MtrCheckbox(0, 0, 0, SQUARE_SIZE, true, checked -> {
			lift.setIsDoubleSided(checked);
			updateControls(true);
		});
		buttonIsDoubleSided.setMessage(doubleSidedText);
		buttonLiftStyle = new MtrButton(0, 0, 0, SQUARE_SIZE, button -> net.minecraft.client.Minecraft.getInstance().setScreen(LiftStyleSelectorScreen.create(lift, this)));
		buttonRotateAnticlockwise = new MtrButton(0, 0, 0, SQUARE_SIZE, rotateAnticlockwiseText, button -> {
			liftDirection = liftDirection.getCounterClockWise();
			lift.setAngle(Angle.fromAngle(liftDirection.toYRot()));
			updateControls(true);
		});
		buttonRotateClockwise = new MtrButton(0, 0, 0, SQUARE_SIZE, rotateClockwiseText, button -> {
			liftDirection = liftDirection.getClockWise();
			lift.setAngle(Angle.fromAngle(liftDirection.toYRot()));
			updateControls(true);
		});

		width1 = Math.max(Math.max(SQUARE_SIZE * 3, GraphicsContext.getTextWidth(doubleSidedText)), Math.max(GraphicsContext.getTextWidth(rotateAnticlockwiseText), GraphicsContext.getTextWidth(rotateClockwiseText))) + TEXT_PADDING * 2;
		width2 = width1 + SQUARE_SIZE;
	}

	@Override
	protected void init() {
		super.init();

		IDrawing.setPositionAndWidth(buttonHeightMinus, 0, 0, SQUARE_SIZE);
		IDrawing.setPositionAndWidth(buttonHeightAdd, width1, 0, SQUARE_SIZE);
		IDrawing.setPositionAndWidth(buttonWidthMinus, 0, SQUARE_SIZE, SQUARE_SIZE);
		IDrawing.setPositionAndWidth(buttonWidthAdd, width1, SQUARE_SIZE, SQUARE_SIZE);
		IDrawing.setPositionAndWidth(buttonDepthMinus, 0, SQUARE_SIZE * 2, SQUARE_SIZE);
		IDrawing.setPositionAndWidth(buttonDepthAdd, width1, SQUARE_SIZE * 2, SQUARE_SIZE);
		IDrawing.setPositionAndWidth(buttonOffsetXMinus, 0, SQUARE_SIZE * 3, SQUARE_SIZE);
		IDrawing.setPositionAndWidth(buttonOffsetXAdd, width1, SQUARE_SIZE * 3, SQUARE_SIZE);
		IDrawing.setPositionAndWidth(buttonOffsetYMinus, 0, SQUARE_SIZE * 4, SQUARE_SIZE);
		IDrawing.setPositionAndWidth(buttonOffsetYAdd, width1, SQUARE_SIZE * 4, SQUARE_SIZE);
		IDrawing.setPositionAndWidth(buttonOffsetZMinus, 0, SQUARE_SIZE * 5, SQUARE_SIZE);
		IDrawing.setPositionAndWidth(buttonOffsetZAdd, width1, SQUARE_SIZE * 5, SQUARE_SIZE);
		IDrawing.setPositionAndWidth(buttonIsDoubleSided, 0, SQUARE_SIZE * 7, width2);
		IDrawing.setPositionAndWidth(buttonLiftStyle, 0, SQUARE_SIZE * 8, width2);
		IDrawing.setPositionAndWidth(buttonRotateAnticlockwise, 0, SQUARE_SIZE * 9, width2);
		IDrawing.setPositionAndWidth(buttonRotateClockwise, 0, SQUARE_SIZE * 10, width2);

		addRenderableWidget(buttonHeightMinus);
		addRenderableWidget(buttonHeightAdd);
		addRenderableWidget(buttonWidthMinus);
		addRenderableWidget(buttonWidthAdd);
		addRenderableWidget(buttonDepthMinus);
		addRenderableWidget(buttonDepthAdd);
		addRenderableWidget(buttonOffsetXMinus);
		addRenderableWidget(buttonOffsetXAdd);
		addRenderableWidget(buttonOffsetYMinus);
		addRenderableWidget(buttonOffsetYAdd);
		addRenderableWidget(buttonOffsetZMinus);
		addRenderableWidget(buttonOffsetZAdd);
		addRenderableWidget(buttonIsDoubleSided);
		addRenderableWidget(buttonLiftStyle);
		addRenderableWidget(buttonRotateAnticlockwise);
		addRenderableWidget(buttonRotateClockwise);
		updateControls(false);
	}

	@Override
	public void render(GraphicsContext graphicsHolder, int mouseX, int mouseY, float delta) {
		final GuiBatch guiDrawing = new GuiBatch(graphicsHolder);
		guiDrawing.beginDrawingRectangle();
		guiDrawing.drawRectangle(0, 0, width2, height, ARGB_BACKGROUND);
		guiDrawing.finishDrawingRectangle();
		super.render(graphicsHolder, mouseX, mouseY, delta);
		graphicsHolder.drawCenteredText(TranslationProvider.TOOLTIP_MTR_RAIL_ACTION_HEIGHT.getMutableText(lift.getHeight()), width2 / 2, TEXT_PADDING, ARGB_WHITE);
		graphicsHolder.drawCenteredText(TranslationProvider.TOOLTIP_MTR_RAIL_ACTION_WIDTH.getMutableText(lift.getWidth()), width2 / 2, SQUARE_SIZE + TEXT_PADDING, ARGB_WHITE);
		graphicsHolder.drawCenteredText(TranslationProvider.TOOLTIP_MTR_RAIL_ACTION_DEPTH.getMutableText(lift.getDepth()), width2 / 2, SQUARE_SIZE * 2 + TEXT_PADDING, ARGB_WHITE);
		graphicsHolder.drawCenteredText(TranslationProvider.GUI_MTR_OFFSET_X.getMutableText(lift.getOffsetX()), width2 / 2, SQUARE_SIZE * 3 + TEXT_PADDING, ARGB_WHITE);
		graphicsHolder.drawCenteredText(TranslationProvider.GUI_MTR_OFFSET_Y.getMutableText(lift.getOffsetY()), width2 / 2, SQUARE_SIZE * 4 + TEXT_PADDING, ARGB_WHITE);
		graphicsHolder.drawCenteredText(TranslationProvider.GUI_MTR_OFFSET_Z.getMutableText(lift.getOffsetZ()), width2 / 2, SQUARE_SIZE * 5 + TEXT_PADDING, ARGB_WHITE);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	private void updateControls(boolean sendUpdate) {
		buttonHeightMinus.active = lift.getHeight() > MIN_DIMENSION;
		buttonHeightAdd.active = lift.getHeight() < MAX_DIMENSION;
		buttonWidthMinus.active = lift.getWidth() > MIN_DIMENSION;
		buttonWidthAdd.active = lift.getWidth() < MAX_DIMENSION;
		buttonDepthMinus.active = lift.getDepth() > MIN_DIMENSION;
		buttonDepthAdd.active = lift.getDepth() < MAX_DIMENSION;
		buttonOffsetXMinus.active = lift.getOffsetX() > -MAX_OFFSET;
		buttonOffsetXAdd.active = lift.getOffsetX() < MAX_OFFSET;
		buttonOffsetYMinus.active = lift.getOffsetY() > -MAX_OFFSET;
		buttonOffsetYAdd.active = lift.getOffsetY() < MAX_OFFSET;
		buttonOffsetZMinus.active = lift.getOffsetZ() > -MAX_OFFSET;
		buttonOffsetZAdd.active = lift.getOffsetZ() < MAX_OFFSET;
		buttonIsDoubleSided.setChecked(lift.getIsDoubleSided());
		buttonLiftStyle.setMessage(TranslationProvider.GUI_MTR_LIFT_STYLE.getText(RenderLifts.getLiftResource(lift.getStyle()).getName()));

		if (sendUpdate) {
			PacketNetwork.Client.sendPacketToServer(new PacketUpdateData(new UpdateDataRequest(MinecraftClientData.getInstance()).addLift(lift)));
		}
	}
}
