package org.mtr.mod.screen;

import net.minecraft.network.chat.Component;
import net.minecraft.client.gui.screens.Screen;
import org.mtr.libraries.it.unimi.dsi.fastutil.longs.LongArrayList;
import org.mtr.libraries.it.unimi.dsi.fastutil.longs.LongCollection;
import org.mtr.libraries.it.unimi.dsi.fastutil.longs.LongList;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.ObjectArrayList;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.ObjectImmutableList;
import net.minecraft.client.gui.components.AbstractWidget;
import org.mtr.mod.render.engine.GraphicsContext;
import org.mtr.mod.client.IDrawing;
import org.mtr.mod.client.MinecraftClientData;
import org.mtr.mod.data.IGui;
import org.mtr.mod.generated.lang.TranslationProvider;

import javax.annotation.Nullable;

public class DashboardListSelectorScreen extends MTRScreenBase implements IGui {

	protected final ObjectImmutableList<DashboardListItem> allData;
	protected final LongCollection selectedIds;

	protected final DashboardList availableList;
	protected final DashboardList selectedList;
	protected final MtrButton buttonDone;

	private final Runnable onClose;
	private final boolean isSingleSelect;
	private final boolean canRepeat;

	public DashboardListSelectorScreen(ObjectImmutableList<DashboardListItem> allData, LongCollection selectedIds, boolean isSingleSelect, boolean canRepeat, @Nullable Screen previousScreen) {
		this(null, allData, selectedIds, isSingleSelect, canRepeat, previousScreen);
	}

	public DashboardListSelectorScreen(@Nullable Runnable onClose, ObjectImmutableList<DashboardListItem> allData, LongCollection selectedIds, boolean isSingleSelect, boolean canRepeat, @Nullable Screen previousScreen) {
		super(previousScreen);
		this.onClose = onClose;
		this.allData = allData;
		this.selectedIds = selectedIds;
		this.isSingleSelect = isSingleSelect;
		this.canRepeat = canRepeat;

		availableList = new DashboardList(null, null, null, null, this::onAdd, null, null, () -> MinecraftClientData.ROUTES_PLATFORMS_SEARCH, text -> MinecraftClientData.ROUTES_PLATFORMS_SEARCH = text);
		selectedList = new DashboardList(null, null, null, this::updateList, null, this::onDelete, () -> selectedIds instanceof LongList ? (LongList) selectedIds : new LongArrayList(), () -> MinecraftClientData.ROUTES_PLATFORMS_SELECTED_SEARCH, text -> MinecraftClientData.ROUTES_PLATFORMS_SELECTED_SEARCH = text);
		buttonDone = new MtrButton(0, 0, 0, SQUARE_SIZE, Component.translatable("gui.done"), button -> onDone());
	}

	@Override
	protected void init() {
		super.init();
		availableList.x = width / 2 - PANEL_WIDTH - SQUARE_SIZE;
		selectedList.x = width / 2 + SQUARE_SIZE;
		availableList.y = selectedList.y = SQUARE_SIZE * 2 - TEXT_PADDING;
		availableList.height = selectedList.height = height - SQUARE_SIZE * 5 + TEXT_PADDING;
		availableList.width = selectedList.width = PANEL_WIDTH;
		availableList.init(this::addRenderableWidget);
		selectedList.init(this::addRenderableWidget);
		IDrawing.setPositionAndWidth(buttonDone, (width - PANEL_WIDTH) / 2, height - SQUARE_SIZE * 2, PANEL_WIDTH);
		addRenderableWidget(buttonDone);
		updateList();
	}

	@Override
	public void tick() {
		availableList.tick();
		selectedList.tick();
	}

	@Override
	public void render(GraphicsContext graphicsHolder, int mouseX, int mouseY, float delta) {
		renderBackground(graphicsHolder);
		availableList.render(graphicsHolder);
		selectedList.render(graphicsHolder, false);
		super.render(graphicsHolder, mouseX, mouseY, delta);
		renderAdditional(graphicsHolder, mouseX, mouseY, delta);
	}

	public void renderAdditional(GraphicsContext graphicsHolder, int mouseX, int mouseY, float delta) {
		graphicsHolder.drawCenteredText(TranslationProvider.GUI_MTR_AVAILABLE.getMutableText(), width / 2 - PANEL_WIDTH / 2 - SQUARE_SIZE, SQUARE_SIZE, ARGB_WHITE);
		graphicsHolder.drawCenteredText(TranslationProvider.GUI_MTR_SELECTED.getMutableText(), width / 2 + PANEL_WIDTH / 2 + SQUARE_SIZE, SQUARE_SIZE, ARGB_WHITE);
	}

	@Override
	public void mouseMoved(double mouseX, double mouseY) {
		availableList.mouseMoved(mouseX, mouseY);
		selectedList.mouseMoved(mouseX, mouseY);
	}

	@Override
	public boolean mouseClicked(double mouseX, double mouseY, int button) {
		return availableList.mouseClicked(mouseX, mouseY, button) || selectedList.mouseClicked(mouseX, mouseY, button) || super.mouseClicked(mouseX, mouseY, button);
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double amount) {
		availableList.mouseScrolled(mouseX, mouseY, amount);
		selectedList.mouseScrolled(mouseX, mouseY, amount);
		return super.mouseScrolled(mouseX, mouseY, amount);
	}

	protected void onDone() {
		onClose();
	}

	@Override
	public void onClose() {
		super.onClose();
		if (onClose != null) {
			onClose.run();
		}
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	protected void updateList() {
		final ObjectArrayList<DashboardListItem> availableData = new ObjectArrayList<>();
		for (final DashboardListItem dashboardListItem : allData) {
			if (canRepeat || !selectedIds.contains(dashboardListItem.id)) {
				availableData.add(dashboardListItem);
			}
		}

		final ObjectArrayList<DashboardListItem> selectedData = new ObjectArrayList<>();
		for (final long selectedId : selectedIds) {
			allData.stream().filter(data -> data.id == selectedId).findFirst().ifPresent(selectedData::add);
		}

		availableList.setData(availableData, false, false, false, false, true, false);
		selectedList.setData(selectedData, false, false, false, canRepeat, false, true);
	}

	private void onAdd(DashboardListItem dashboardListItem, int index) {
		if (isSingleSelect) {
			selectedIds.clear();
		}
		selectedIds.add(dashboardListItem.id);
		updateList();
	}

	private void onDelete(DashboardListItem dashboardListItem, int index) {
		if (canRepeat && selectedIds instanceof LongList) {
			((LongList) selectedIds).removeLong(index);
		} else {
			selectedIds.rem(dashboardListItem.id);
		}
		updateList();
	}
}
