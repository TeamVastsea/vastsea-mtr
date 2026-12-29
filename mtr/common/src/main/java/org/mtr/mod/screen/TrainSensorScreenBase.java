package org.mtr.mod.screen;

import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import org.mtr.mod.render.engine.GraphicsContext;
import net.minecraft.client.gui.screens.Screen;
import org.mtr.mod.packet.PacketNetwork;

import org.mtr.core.data.Route;
import org.mtr.libraries.it.unimi.dsi.fastutil.longs.LongAVLTreeSet;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.ObjectArrayList;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.ObjectImmutableList;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.ObjectObjectImmutablePair;
import org.mtr.mod.Init;
import org.mtr.mod.InitClient;
import org.mtr.mod.block.BlockTrainSensorBase;
import org.mtr.mod.client.IDrawing;
import org.mtr.mod.client.MinecraftClientData;
import org.mtr.mod.data.IGui;
import org.mtr.mod.generated.lang.TranslationProvider;
import org.mtr.mod.packet.PacketUpdateTrainSensorConfig;

import java.util.stream.Collectors;

public abstract class TrainSensorScreenBase extends MTRScreenBase implements IGui {

	private boolean stoppedOnly;
	private boolean movingOnly;

	protected final BlockPos blockPos;
	protected final ValidatedEditBox[] textFields;

	private final LongAVLTreeSet filterRouteIds;
	private final int textFieldCount;
	private final MutableComponent[] textFieldLabels;
	private final MtrCheckbox stoppedOnlyCheckbox;
	private final MtrCheckbox movingOnlyCheckbox;
	private final MtrButton filterButton;
	private final boolean hasSpeedCheckboxes;
	private final int yStart;

	@SafeVarargs
	public TrainSensorScreenBase(BlockPos blockPos, boolean hasSpeedCheckboxes, ObjectObjectImmutablePair<ValidatedEditBox, MutableComponent>... textFieldsAndLabels) {
		super();
		this.blockPos = blockPos;

		textFieldCount = textFieldsAndLabels.length;
		textFields = new ValidatedEditBox[textFieldCount];
		textFieldLabels = new MutableComponent[textFieldCount];

		for (int i = 0; i < textFieldCount; i++) {
			textFields[i] = textFieldsAndLabels[i].left();
			textFieldLabels[i] = textFieldsAndLabels[i].right();
		}

		final ClientLevel clientWorld = Minecraft.getInstance().level;
		if (clientWorld == null) {
			filterRouteIds = new LongAVLTreeSet();
		} else {
			final BlockEntity blockEntity = clientWorld.getBlockEntity(blockPos);
			if (blockEntity != null && blockEntity instanceof BlockTrainSensorBase.BlockEntityBase) {
				filterRouteIds = ((BlockTrainSensorBase.BlockEntityBase) blockEntity).getRouteIds();
				stoppedOnly = ((BlockTrainSensorBase.BlockEntityBase) blockEntity).getStoppedOnly();
				movingOnly = ((BlockTrainSensorBase.BlockEntityBase) blockEntity).getMovingOnly();
			} else {
				filterRouteIds = new LongAVLTreeSet();
			}
		}

		stoppedOnlyCheckbox = new MtrCheckbox(0, 0, 0, SQUARE_SIZE, true, checked -> setChecked(checked, movingOnly));
		stoppedOnlyCheckbox.setMessage(TranslationProvider.GUI_MTR_STOPPED_ONLY.getText());
		movingOnlyCheckbox = new MtrCheckbox(0, 0, 0, SQUARE_SIZE, true, checked -> setChecked(stoppedOnly, checked));
		movingOnlyCheckbox.setMessage(TranslationProvider.GUI_MTR_MOVING_ONLY.getText());

		filterButton = new MtrButton(0, 0, 0, SQUARE_SIZE, button -> {
			final ObjectArrayList<DashboardListItem> routes = MinecraftClientData.getInstance().simplifiedRoutes.stream().map(simplifiedRoute -> new DashboardListItem(simplifiedRoute.getId(), simplifiedRoute.getName(), simplifiedRoute.getColor())).sorted().collect(Collectors.toCollection(ObjectArrayList::new));
			net.minecraft.client.Minecraft.getInstance().setScreen(new DashboardListSelectorScreen(new ObjectImmutableList<>(routes), filterRouteIds, false, false, this));
		});

		this.hasSpeedCheckboxes = hasSpeedCheckboxes;
		yStart = (textFieldCount == 0 ? SQUARE_SIZE : SQUARE_SIZE * 3 + TEXT_HEIGHT + TEXT_PADDING * 2 + TEXT_FIELD_PADDING) + (hasSpeedCheckboxes ? 2 * SQUARE_SIZE : 0);
	}

	@Override
	protected void init() {
		super.init();

		final int textFieldWidth = textFieldCount == 0 ? 0 : (width - SQUARE_SIZE * 2) / textFieldCount;
		for (int i = 0; i < textFieldCount; i++) {
			IDrawing.setPositionAndWidth(textFields[i], SQUARE_SIZE + TEXT_FIELD_PADDING / 2 + textFieldWidth * i, SQUARE_SIZE + TEXT_HEIGHT + TEXT_PADDING + TEXT_FIELD_PADDING / 2, textFieldWidth - TEXT_FIELD_PADDING);
			addRenderableWidget(textFields[i]);
		}

		if (hasSpeedCheckboxes) {
			IDrawing.setPositionAndWidth(stoppedOnlyCheckbox, SQUARE_SIZE, yStart - SQUARE_SIZE * 2, PANEL_WIDTH);
			IDrawing.setPositionAndWidth(movingOnlyCheckbox, SQUARE_SIZE, yStart - SQUARE_SIZE, PANEL_WIDTH);
			addRenderableWidget(stoppedOnlyCheckbox);
			addRenderableWidget(movingOnlyCheckbox);
			setChecked(stoppedOnly, movingOnly);
		}

		IDrawing.setPositionAndWidth(filterButton, SQUARE_SIZE, yStart + SQUARE_SIZE * 2, PANEL_WIDTH / 2);
		filterButton.setMessage(Component.translatable("selectWorld.edit"));
		addRenderableWidget(filterButton);
	}

	@Override
	public void tick() {
		for (final ValidatedEditBox textField : textFields) {
			textField.tick();
		}
	}

	@Override
	public void render(GraphicsContext graphicsHolder, int mouseX, int mouseY, float delta) {
		try {
			renderBackground(graphicsHolder);
			for (int i = 0; i < textFieldCount; i++) {
				graphicsHolder.drawText(textFieldLabels[i], SQUARE_SIZE + ((width - SQUARE_SIZE * 2) / textFieldLabels.length) * i, SQUARE_SIZE, ARGB_WHITE, false, GraphicsContext.getDefaultLight());
			}
			graphicsHolder.drawText(TranslationProvider.GUI_MTR_FILTERED_ROUTES.getMutableText(filterRouteIds.size()), SQUARE_SIZE, yStart + TEXT_PADDING, ARGB_WHITE, false, GraphicsContext.getDefaultLight());
			graphicsHolder.drawText((filterRouteIds.isEmpty() ? TranslationProvider.GUI_MTR_FILTERED_ROUTES_EMPTY : TranslationProvider.GUI_MTR_FILTERED_ROUTES_CONDITION).getMutableText(), SQUARE_SIZE, yStart + SQUARE_SIZE + TEXT_PADDING, ARGB_WHITE, false, GraphicsContext.getDefaultLight());
			int i = 0;
			for (final long routeId : filterRouteIds) {
				final Route route = MinecraftClientData.getInstance().routeIdMap.get(routeId);
				if (route != null) {
					graphicsHolder.drawText(Component.literal(IGui.formatStationName(route.getName())), SQUARE_SIZE, yStart + SQUARE_SIZE * 3 + TEXT_PADDING + i, ARGB_WHITE, false, GraphicsContext.getDefaultLight());
				}
				i += TEXT_HEIGHT;
			}
			renderAdditional(graphicsHolder);
			super.render(graphicsHolder, mouseX, mouseY, delta);
		} catch (Exception e) {
			Init.LOGGER.error("", e);
		}
	}

	@Override
	public void onClose() {
		sendUpdate(blockPos, filterRouteIds, stoppedOnly, movingOnly);
		super.onClose();
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	protected void renderAdditional(GraphicsContext graphicsHolder) {
	}

	protected void sendUpdate(BlockPos blockPos, LongAVLTreeSet filterRouteIds, boolean stoppedOnly, boolean movingOnly) {
		PacketNetwork.Client.sendPacketToServer(new PacketUpdateTrainSensorConfig(blockPos, filterRouteIds, stoppedOnly, movingOnly));
	}

	private void setChecked(boolean newStoppedOnly, boolean newMovingOnly) {
		if (newMovingOnly && stoppedOnly) {
			stoppedOnly = false;
		} else {
			stoppedOnly = newStoppedOnly;
		}
		if (newStoppedOnly && movingOnly) {
			movingOnly = false;
		} else {
			movingOnly = newMovingOnly;
		}
		stoppedOnlyCheckbox.setChecked(stoppedOnly);
		movingOnlyCheckbox.setChecked(movingOnly);
	}
}
