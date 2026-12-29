package org.mtr.mod.screen;

import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import org.mtr.mod.render.engine.GraphicsContext;
import net.minecraft.client.gui.screens.Screen;
import org.mtr.mod.packet.PacketNetwork;

import org.mtr.core.tool.Utilities;
import org.mtr.libraries.it.unimi.dsi.fastutil.longs.LongArrayList;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.ObjectArrayList;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.ObjectImmutableList;
import org.mtr.mod.InitClient;
import org.mtr.mod.block.BlockEyeCandy;
import org.mtr.mod.client.CustomResourceLoader;
import org.mtr.mod.client.IDrawing;
import org.mtr.mod.data.IGui;
import org.mtr.mod.generated.lang.TranslationProvider;
import org.mtr.mod.packet.PacketUpdateEyeCandyConfig;
import org.mtr.mod.resource.ObjectResource;

public class EyeCandyScreen extends MTRScreenBase implements IGui {

	private final MtrButton buttonSelectModel;
	private final ValidatedEditBox textFieldTranslateX;
	private final ValidatedEditBox textFieldTranslateY;
	private final ValidatedEditBox textFieldTranslateZ;
	private final ValidatedEditBox textFieldRotateX;
	private final ValidatedEditBox textFieldRotateY;
	private final ValidatedEditBox textFieldRotateZ;
	private final MtrCheckbox buttonFullBrightness;

	private static final MutableComponent SELECT_MODEL_TEXT = TranslationProvider.GUI_MTR_SELECT_MODEL.getMutableText();
	private static final MutableComponent MODEL_TRANSLATION_TEXT = TranslationProvider.GUI_MTR_MODEL_TRANSLATION.getMutableText();
	private static final MutableComponent MODEL_ROTATION_TEXT = TranslationProvider.GUI_MTR_MODEL_ROTATION.getMutableText();
	private static final MutableComponent X_TEXT = Component.literal("X");
	private static final MutableComponent Y_TEXT = Component.literal("Y");
	private static final MutableComponent Z_TEXT = Component.literal("Z");
	private static final int MAX_NUMBER_TEXT_LENGTH = 10;

	private final BlockPos blockPos;
	private final BlockEyeCandy.BlockEntity blockEntity;
	private final ObjectImmutableList<ObjectResource> loadedObjects = CustomResourceLoader.getObjects();
	private final LongArrayList selectedModelIndices = new LongArrayList();
	private final int xStart;

	public EyeCandyScreen(BlockPos blockPos, BlockEyeCandy.BlockEntity blockEntity) {
		super();
		this.blockPos = blockPos;
		this.blockEntity = blockEntity;

		final ObjectArrayList<DashboardListItem> objectsForList = new ObjectArrayList<>();
		for (int i = 0; i < loadedObjects.size(); i++) {
			final ObjectResource objectResource = loadedObjects.get(i);
			objectsForList.add(new DashboardListItem(i, objectResource.getName(), objectResource.getColor() | ARGB_BLACK));
			if (objectResource.getId().equals(blockEntity.getModelId())) {
				selectedModelIndices.add(i);
			}
		}

		buttonSelectModel = new MtrButton(0, 0, 0, SQUARE_SIZE, button -> net.minecraft.client.Minecraft.getInstance().setScreen(new EyeCandyObjectSelectionScreen(new ObjectImmutableList<>(objectsForList), selectedModelIndices, this::sendUpdate, this)));
		buttonSelectModel.setMessage(Component.translatable("selectWorld.edit"));
		textFieldTranslateX = new ValidatedEditBox(0, 0, 0, SQUARE_SIZE, MAX_NUMBER_TEXT_LENGTH, ValidatedEditBox.TextCase.DEFAULT, "[^\\d.-]", null);
		textFieldTranslateX.setResponder(text -> sendUpdate());
		textFieldTranslateY = new ValidatedEditBox(0, 0, 0, SQUARE_SIZE, MAX_NUMBER_TEXT_LENGTH, ValidatedEditBox.TextCase.DEFAULT, "[^\\d.-]", null);
		textFieldTranslateY.setResponder(text -> sendUpdate());
		textFieldTranslateZ = new ValidatedEditBox(0, 0, 0, SQUARE_SIZE, MAX_NUMBER_TEXT_LENGTH, ValidatedEditBox.TextCase.DEFAULT, "[^\\d.-]", null);
		textFieldTranslateZ.setResponder(text -> sendUpdate());
		textFieldRotateX = new ValidatedEditBox(0, 0, 0, SQUARE_SIZE, MAX_NUMBER_TEXT_LENGTH, ValidatedEditBox.TextCase.DEFAULT, "[^\\d.-]", null);
		textFieldRotateX.setResponder(text -> sendUpdate());
		textFieldRotateY = new ValidatedEditBox(0, 0, 0, SQUARE_SIZE, MAX_NUMBER_TEXT_LENGTH, ValidatedEditBox.TextCase.DEFAULT, "[^\\d.-]", null);
		textFieldRotateY.setResponder(text -> sendUpdate());
		textFieldRotateZ = new ValidatedEditBox(0, 0, 0, SQUARE_SIZE, MAX_NUMBER_TEXT_LENGTH, ValidatedEditBox.TextCase.DEFAULT, "[^\\d.-]", null);
		textFieldRotateZ.setResponder(text -> sendUpdate());
		buttonFullBrightness = new MtrCheckbox(0, 0, 0, SQUARE_SIZE, true, checked -> sendUpdate());
		buttonFullBrightness.setMessage(TranslationProvider.GUI_MTR_MODEL_FULL_BRIGHTNESS.getText());

		xStart = Math.max(GraphicsContext.getTextWidth(X_TEXT), Math.max(GraphicsContext.getTextWidth(Y_TEXT), GraphicsContext.getTextWidth(Z_TEXT)));
	}

	@Override
	protected void init() {
		super.init();

		IDrawing.setPositionAndWidth(buttonSelectModel, SQUARE_SIZE + GraphicsContext.getTextWidth(SELECT_MODEL_TEXT) + TEXT_PADDING, SQUARE_SIZE, SQUARE_SIZE * 3);
		IDrawing.setPositionAndWidth(textFieldTranslateX, SQUARE_SIZE + xStart + TEXT_PADDING, SQUARE_SIZE * 3 + TEXT_FIELD_PADDING / 2, SQUARE_SIZE * 4);
		IDrawing.setPositionAndWidth(textFieldTranslateY, SQUARE_SIZE + xStart + TEXT_PADDING, SQUARE_SIZE * 4 + TEXT_FIELD_PADDING * 3 / 2, SQUARE_SIZE * 4);
		IDrawing.setPositionAndWidth(textFieldTranslateZ, SQUARE_SIZE + xStart + TEXT_PADDING, SQUARE_SIZE * 5 + TEXT_FIELD_PADDING * 5 / 2, SQUARE_SIZE * 4);
		IDrawing.setPositionAndWidth(textFieldRotateX, width / 2 + xStart + TEXT_PADDING, SQUARE_SIZE * 3 + TEXT_FIELD_PADDING / 2, SQUARE_SIZE * 4);
		IDrawing.setPositionAndWidth(textFieldRotateY, width / 2 + xStart + TEXT_PADDING, SQUARE_SIZE * 4 + TEXT_FIELD_PADDING * 3 / 2, SQUARE_SIZE * 4);
		IDrawing.setPositionAndWidth(textFieldRotateZ, width / 2 + xStart + TEXT_PADDING, SQUARE_SIZE * 5 + TEXT_FIELD_PADDING * 5 / 2, SQUARE_SIZE * 4);
		IDrawing.setPositionAndWidth(buttonFullBrightness, width / 2, SQUARE_SIZE, width);

		textFieldTranslateX.setValue(String.valueOf(blockEntity.getTranslateX()));
		textFieldTranslateY.setValue(String.valueOf(blockEntity.getTranslateY()));
		textFieldTranslateZ.setValue(String.valueOf(blockEntity.getTranslateZ()));
		textFieldRotateX.setValue(String.valueOf(Math.toDegrees(blockEntity.getRotateX())));
		textFieldRotateY.setValue(String.valueOf(Math.toDegrees(blockEntity.getRotateY())));
		textFieldRotateZ.setValue(String.valueOf(Math.toDegrees(blockEntity.getRotateZ())));
		buttonFullBrightness.setChecked(blockEntity.getFullBrightness());

		addRenderableWidget(buttonSelectModel);
		addRenderableWidget(textFieldTranslateX);
		addRenderableWidget(textFieldTranslateY);
		addRenderableWidget(textFieldTranslateZ);
		addRenderableWidget(textFieldRotateX);
		addRenderableWidget(textFieldRotateY);
		addRenderableWidget(textFieldRotateZ);
		addRenderableWidget(buttonFullBrightness);
	}

	@Override
	public void tick() {
		super.tick();
		textFieldTranslateX.tick();
		textFieldTranslateY.tick();
		textFieldTranslateZ.tick();
		textFieldRotateX.tick();
		textFieldRotateY.tick();
		textFieldRotateZ.tick();
	}

	@Override
	public void render(GraphicsContext graphicsHolder, int mouseX, int mouseY, float delta) {
		renderBackground(graphicsHolder);
		super.render(graphicsHolder, mouseX, mouseY, delta);
		graphicsHolder.drawText(SELECT_MODEL_TEXT, SQUARE_SIZE, SQUARE_SIZE + TEXT_PADDING, ARGB_WHITE, false, GraphicsContext.getDefaultLight());
		graphicsHolder.drawText(MODEL_TRANSLATION_TEXT, SQUARE_SIZE, SQUARE_SIZE * 2 + TEXT_PADDING, ARGB_WHITE, false, GraphicsContext.getDefaultLight());
		graphicsHolder.drawText(X_TEXT, SQUARE_SIZE, SQUARE_SIZE * 3 + TEXT_FIELD_PADDING / 2 + TEXT_PADDING, ARGB_WHITE, false, GraphicsContext.getDefaultLight());
		graphicsHolder.drawText(Y_TEXT, SQUARE_SIZE, SQUARE_SIZE * 4 + TEXT_FIELD_PADDING * 3 / 2 + TEXT_PADDING, ARGB_WHITE, false, GraphicsContext.getDefaultLight());
		graphicsHolder.drawText(Z_TEXT, SQUARE_SIZE, SQUARE_SIZE * 5 + TEXT_FIELD_PADDING * 5 / 2 + TEXT_PADDING, ARGB_WHITE, false, GraphicsContext.getDefaultLight());
		graphicsHolder.drawText(MODEL_ROTATION_TEXT, width / 2, SQUARE_SIZE * 2 + TEXT_PADDING, ARGB_WHITE, false, GraphicsContext.getDefaultLight());
		graphicsHolder.drawText(X_TEXT, width / 2, SQUARE_SIZE * 3 + TEXT_FIELD_PADDING / 2 + TEXT_PADDING, ARGB_WHITE, false, GraphicsContext.getDefaultLight());
		graphicsHolder.drawText(Y_TEXT, width / 2, SQUARE_SIZE * 4 + TEXT_FIELD_PADDING * 3 / 2 + TEXT_PADDING, ARGB_WHITE, false, GraphicsContext.getDefaultLight());
		graphicsHolder.drawText(Z_TEXT, width / 2, SQUARE_SIZE * 5 + TEXT_FIELD_PADDING * 5 / 2 + TEXT_PADDING, ARGB_WHITE, false, GraphicsContext.getDefaultLight());
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	private void sendUpdate() {
		PacketNetwork.Client.sendPacketToServer(new PacketUpdateEyeCandyConfig(
				blockPos,
				selectedModelIndices.isEmpty() ? null : Utilities.getElement(loadedObjects, (int) selectedModelIndices.getLong(0)).getId(),
				parse(textFieldTranslateX.getValue()),
				parse(textFieldTranslateY.getValue()),
				parse(textFieldTranslateZ.getValue()),
				(float) Math.toRadians(parse(textFieldRotateX.getValue())),
				(float) Math.toRadians(parse(textFieldRotateY.getValue())),
				(float) Math.toRadians(parse(textFieldRotateZ.getValue())),
				buttonFullBrightness.selected()
		));
	}

	private static float parse(String text) {
		try {
			return Float.parseFloat(text);
		} catch (Exception ignored) {
			return 0;
		}
	}
}
