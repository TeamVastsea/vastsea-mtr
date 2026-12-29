package org.mtr.mod.screen;

import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import org.mtr.mod.render.engine.GraphicsContext;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.util.Mth;

import org.mtr.mod.packet.PacketNetwork;

import org.mtr.core.data.Platform;
import org.mtr.core.data.Station;
import org.mtr.core.tool.Utilities;
import org.mtr.libraries.it.unimi.dsi.fastutil.longs.LongAVLTreeSet;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.ObjectArrayList;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.ObjectImmutableList;
import org.mtr.mod.Init;
import org.mtr.mod.InitClient;
import org.mtr.mod.block.BlockPIDSBase;
import org.mtr.mod.client.IDrawing;
import org.mtr.mod.client.MinecraftClientData;
import org.mtr.mod.data.IGui;
import org.mtr.mod.generated.lang.TranslationProvider;
import org.mtr.mod.packet.PacketUpdatePIDSConfig;

import java.util.Collections;
import java.util.stream.Collectors;

public class PIDSConfigScreen extends MTRScreenBase implements IGui {

	private final BlockPos blockPos;
	private final String[] messages;
	private final boolean[] hideArrivalArray;
	private final ValidatedEditBox[] textFieldMessages;
	private final MtrCheckbox[] buttonsHideArrival;
	private final ValidatedEditBox displayPageInput;
	private final MutableComponent messageText = TranslationProvider.GUI_MTR_PIDS_MESSAGE.getMutableText();
	private final MutableComponent hideArrivalText = TranslationProvider.GUI_MTR_HIDE_ARRIVAL.getMutableText();
	private final MtrCheckbox selectAllCheckbox;
	private final MtrButton filterButton;
	private final MtrTexturedButton buttonPrevPage;
	private final MtrTexturedButton buttonNextPage;
	private final LongAVLTreeSet filterPlatformIds;
	private final int displayPage;
	private final int maxArrivals;
	private int page = 0;

	private static final int MAX_MESSAGE_LENGTH = 2048;
	private static final int TEXT_FIELDS_Y_OFFSET = SQUARE_SIZE * 8 + TEXT_FIELD_PADDING / 2;

	public PIDSConfigScreen(BlockPos blockPos, int maxArrivals) {
		super();
		this.blockPos = blockPos;
		this.maxArrivals = maxArrivals;
		messages = new String[maxArrivals];
		for (int i = 0; i < maxArrivals; i++) {
			messages[i] = "";
		}
		hideArrivalArray = new boolean[maxArrivals];

		selectAllCheckbox = new MtrCheckbox(0, 0, 0, SQUARE_SIZE, true, checked -> {
		});
		selectAllCheckbox.setMessage(TranslationProvider.GUI_MTR_AUTOMATICALLY_DETECT_NEARBY_PLATFORM.getText());

		textFieldMessages = new ValidatedEditBox[maxArrivals];
		for (int i = 0; i < maxArrivals; i++) {
			textFieldMessages[i] = new ValidatedEditBox(0, 0, 0, SQUARE_SIZE, MAX_MESSAGE_LENGTH, ValidatedEditBox.TextCase.DEFAULT, null, "");
		}

		buttonsHideArrival = new MtrCheckbox[maxArrivals];
		for (int i = 0; i < maxArrivals; i++) {
			buttonsHideArrival[i] = new MtrCheckbox(0, 0, 0, SQUARE_SIZE, true, checked -> {
			});
			buttonsHideArrival[i].setMessage(hideArrivalText);
		}

		buttonPrevPage = TexturedButtonWidgetHelper.create(0, 0, 0, SQUARE_SIZE, new ResourceLocation("textures/gui/sprites/mtr/icon_left.png"), new ResourceLocation("textures/gui/sprites/mtr/icon_left_highlighted.png"), button -> setPage(page - 1));
		buttonNextPage = TexturedButtonWidgetHelper.create(0, 0, 0, SQUARE_SIZE, new ResourceLocation("textures/gui/sprites/mtr/icon_right.png"), new ResourceLocation("textures/gui/sprites/mtr/icon_right_highlighted.png"), button -> setPage(page + 1));

		final ClientLevel clientWorld = Minecraft.getInstance().level;
		if (clientWorld == null) {
			filterPlatformIds = new LongAVLTreeSet();
			displayPage = 0;
		} else {
			final BlockEntity blockEntity = clientWorld.getBlockEntity(blockPos);
			if (blockEntity != null && blockEntity instanceof BlockPIDSBase.BlockEntityBase) {
				filterPlatformIds = ((BlockPIDSBase.BlockEntityBase) blockEntity).getPlatformIds();
				for (int i = 0; i < maxArrivals; i++) {
					messages[i] = ((BlockPIDSBase.BlockEntityBase) blockEntity).getMessage(i);
					hideArrivalArray[i] = ((BlockPIDSBase.BlockEntityBase) blockEntity).getHideArrival(i);
				}
				displayPage = ((BlockPIDSBase.BlockEntityBase) blockEntity).getDisplayPage();
			} else {
				filterPlatformIds = new LongAVLTreeSet();
				displayPage = 0;
			}
		}

		filterButton = getPlatformFilterButton(blockPos, selectAllCheckbox, filterPlatformIds, this);
		displayPageInput = new ValidatedEditBox(0, 0, 0, SQUARE_SIZE, 3, ValidatedEditBox.TextCase.DEFAULT, "\\D", "1");
	}

	@Override
	protected void init() {
		super.init();
		final int customMessageWidth = GraphicsContext.getTextWidth(messageText) + SQUARE_SIZE + TEXT_PADDING;
		final int textWidth = GraphicsContext.getTextWidth(hideArrivalText) + SQUARE_SIZE + TEXT_PADDING * 2;

		IDrawing.setPositionAndWidth(selectAllCheckbox, SQUARE_SIZE, SQUARE_SIZE, PANEL_WIDTH);
		selectAllCheckbox.setChecked(filterPlatformIds.isEmpty());
		addRenderableWidget(selectAllCheckbox);

		IDrawing.setPositionAndWidth(filterButton, SQUARE_SIZE, SQUARE_SIZE * 3, PANEL_WIDTH / 2);
		filterButton.setMessage(Component.translatable("selectWorld.edit"));
		addRenderableWidget(filterButton);

		IDrawing.setPositionAndWidth(displayPageInput, SQUARE_SIZE + TEXT_FIELD_PADDING / 2, SQUARE_SIZE * 5 + TEXT_FIELD_PADDING / 2, PANEL_WIDTH / 2 - TEXT_FIELD_PADDING);
		displayPageInput.setValue(String.valueOf(displayPage + 1));
		addRenderableWidget(displayPageInput);

		IDrawing.setPositionAndWidth(buttonPrevPage, customMessageWidth, SQUARE_SIZE * 7, SQUARE_SIZE);
		addRenderableWidget(buttonPrevPage);

		IDrawing.setPositionAndWidth(buttonNextPage, customMessageWidth + SQUARE_SIZE * 3, SQUARE_SIZE * 7, SQUARE_SIZE);
		addRenderableWidget(buttonNextPage);

		for (int i = 0; i < textFieldMessages.length; i++) {
			final ValidatedEditBox textFieldMessage = textFieldMessages[i];
			final int y = TEXT_FIELDS_Y_OFFSET + (SQUARE_SIZE + TEXT_FIELD_PADDING) * (i % getMaxArrivalsPerPage());
			IDrawing.setPositionAndWidth(textFieldMessage, SQUARE_SIZE + TEXT_FIELD_PADDING / 2, y, width - SQUARE_SIZE * 2 - TEXT_FIELD_PADDING - textWidth);
			textFieldMessage.setValue(messages[i]);
			addRenderableWidget(textFieldMessage);

			final MtrCheckbox buttonHideArrival = buttonsHideArrival[i];
			IDrawing.setPositionAndWidth(buttonHideArrival, width - SQUARE_SIZE - textWidth + TEXT_PADDING, y + TEXT_FIELD_PADDING / 2, textWidth);
			buttonHideArrival.setChecked(hideArrivalArray[i]);
			addRenderableWidget(buttonHideArrival);
		}

		setPage(0);
	}

	private void setPage(int newPage) {
		final int maxArrivalsPerPage = getMaxArrivalsPerPage();
		final int maxPages = getMaxPages() - 1;
		page = Mth.clamp(newPage, 0, maxPages);
		for (int i = 0; i < textFieldMessages.length; i++) {
			textFieldMessages[i].visible = i / maxArrivalsPerPage == page;
		}
		for (int i = 0; i < buttonsHideArrival.length; i++) {
			buttonsHideArrival[i].visible = i / maxArrivalsPerPage == page;
		}
		buttonPrevPage.visible = page > 0;
		buttonNextPage.visible = page < maxPages;
	}

	@Override
	public void tick() {
		for (final ValidatedEditBox textFieldMessage : textFieldMessages) {
			textFieldMessage.tick();
		}
	}

	@Override
	public void onClose() {
		for (int i = 0; i < textFieldMessages.length; i++) {
			messages[i] = textFieldMessages[i].getValue();
			hideArrivalArray[i] = buttonsHideArrival[i].selected();
		}
		if (selectAllCheckbox.selected()) {
			filterPlatformIds.clear();
		}
		int displayPage = 0;
		try {
			displayPage = Math.max(0, Integer.parseInt(displayPageInput.getValue()) - 1);
		} catch (Exception e) {
			Init.LOGGER.error("", e);
		}
		PacketNetwork.Client.sendPacketToServer(new PacketUpdatePIDSConfig(blockPos, messages, hideArrivalArray, filterPlatformIds, displayPage));
		super.onClose();
	}

	@Override
	public void render(GraphicsContext graphicsHolder, int mouseX, int mouseY, float delta) {
		renderBackground(graphicsHolder);
		graphicsHolder.drawText(TranslationProvider.GUI_MTR_DISPLAY_PAGE.getMutableText(), SQUARE_SIZE, SQUARE_SIZE * 4 + TEXT_PADDING, ARGB_WHITE, false, GraphicsContext.getDefaultLight());
		graphicsHolder.drawText(TranslationProvider.GUI_MTR_FILTERED_PLATFORMS.getMutableText(selectAllCheckbox.selected() ? 0 : filterPlatformIds.size()), SQUARE_SIZE, SQUARE_SIZE * 2 + TEXT_PADDING, ARGB_WHITE, false, GraphicsContext.getDefaultLight());
		graphicsHolder.drawText(messageText, SQUARE_SIZE, SQUARE_SIZE * 7 + TEXT_PADDING, ARGB_WHITE, false, GraphicsContext.getDefaultLight());
		final int maxPages = getMaxPages();
		if (maxPages > 1) {
			graphicsHolder.drawCenteredText(String.format("%s/%s", page + 1, maxPages), SQUARE_SIZE * 3 + GraphicsContext.getTextWidth(messageText) + TEXT_PADDING, SQUARE_SIZE * 7 + TEXT_PADDING, ARGB_WHITE);
		}
		super.render(graphicsHolder, mouseX, mouseY, delta);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	private int getMaxArrivalsPerPage() {
		return Math.max(1, (height - TEXT_FIELDS_Y_OFFSET - SQUARE_SIZE) / (SQUARE_SIZE + TEXT_FIELD_PADDING));
	}

	private int getMaxPages() {
		return (int) Math.ceil((float) maxArrivals / getMaxArrivalsPerPage());
	}

	public static MtrButton getPlatformFilterButton(BlockPos blockPos, MtrCheckbox selectAllCheckbox, LongAVLTreeSet filterPlatformIds, Screen thisScreen) {
		return new MtrButton(0, 0, 0, SQUARE_SIZE, button -> {
			final Station station = InitClient.findStation(blockPos);

			final ObjectImmutableList<DashboardListItem> platformsForList;
			if (station != null) {
				platformsForList = getPlatformsForList(new ObjectArrayList<>(station.savedRails));
			} else {
				ObjectArrayList<Platform> nearbyPlatforms = new ObjectArrayList<>();
				InitClient.findClosePlatform(blockPos.below(4), 5, nearbyPlatforms::add);
				platformsForList = getPlatformsForList(nearbyPlatforms);
			}

			if (selectAllCheckbox.selected()) {
				filterPlatformIds.clear();
			}

			net.minecraft.client.Minecraft.getInstance().setScreen(new DashboardListSelectorScreen(() -> selectAllCheckbox.setChecked(filterPlatformIds.isEmpty()), new ObjectImmutableList<>(platformsForList), filterPlatformIds, false, false, thisScreen));
		});
	}

	public static ObjectImmutableList<DashboardListItem> getPlatformsForList(ObjectArrayList<Platform> platforms) {
		final ObjectArrayList<DashboardListItem> platformsForList = new ObjectArrayList<>();
		Collections.sort(platforms);
		platforms.forEach(platform -> platformsForList.add(new DashboardListItem(platform.getId(), platform.getName() + " " + IGui.mergeStations(MinecraftClientData.getInstance().simplifiedRoutes
				.stream()
				.filter(simplifiedRoute -> simplifiedRoute.getPlatformIndex(platform.getId()) >= 0)
				.map(simplifiedRoute -> Utilities.getElement(simplifiedRoute.getPlatforms(), -1).getStationName())
				.collect(Collectors.toList())
		), 0)));
		return new ObjectImmutableList<>(platformsForList);
	}
}
