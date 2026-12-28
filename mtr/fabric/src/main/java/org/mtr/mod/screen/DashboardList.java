package org.mtr.mod.screen;

import org.mtr.core.data.Route;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.ObjectArrayList;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.ObjectSet;
import org.mtr.mapping.holder.ClickableWidget;
import org.mtr.mapping.holder.Identifier;
import org.mtr.mapping.holder.MathHelper;
import org.mtr.mapping.holder.Screen;
import org.mtr.mapping.mapper.GraphicsHolder;
import org.mtr.mapping.mapper.GuiDrawing;
import org.mtr.mapping.mapper.TextFieldWidgetExtension;
import org.mtr.mapping.mapper.TexturedButtonWidgetExtension;
import org.mtr.mapping.tool.TextCase;
import org.mtr.mod.client.IDrawing;
import org.mtr.mod.client.MinecraftClientData;
import org.mtr.mod.data.IGui;
import org.mtr.mod.generated.lang.TranslationProvider;

import javax.annotation.Nullable;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Supplier;

public class DashboardList implements IGui {

	public int x;
	public int y;
	public int width;
	public int height;

	private final TextFieldWidgetExtension textFieldSearch;

	private final TexturedButtonWidgetExtension buttonPrevPage;
	private final TexturedButtonWidgetExtension buttonNextPage;

	private final TexturedButtonWidgetExtension buttonFind;
	private final TexturedButtonWidgetExtension buttonDrawArea;
	private final TexturedButtonWidgetExtension buttonEdit;
	private final TexturedButtonWidgetExtension buttonUp;
	private final TexturedButtonWidgetExtension buttonDown;
	private final TexturedButtonWidgetExtension buttonAdd;
	private final TexturedButtonWidgetExtension buttonDelete;

	private final Supplier<String> getSearch;
	private final Consumer<String> setSearch;

	private ObjectArrayList<DashboardListItem> dataSorted = new ObjectArrayList<>();
	private List<DashboardRouteGroups.Row> visibleRows = Collections.emptyList();
	private final Set<String> expandedRouteGroups = new HashSet<>();
	private boolean groupRoutes;
	private String lastSearch = "";
	private double lastMouseX = -1, lastMouseY = -1;
	private int hoverIndex = -1, page, totalPages;

	private boolean visible = true;
	private boolean hasFind;
	private boolean hasDrawArea;
	private boolean hasEdit;
	private boolean hasSort;
	private boolean hasAdd;
	private boolean hasDelete;

	private int topOffset() {
		return (width < SQUARE_SIZE * 6 ? SQUARE_SIZE * 2 : SQUARE_SIZE) + TEXT_FIELD_PADDING;
	}

	private void positionSearch() {
		final boolean narrow = width < SQUARE_SIZE * 6;
		IDrawing.setPositionAndWidth(textFieldSearch, x + (narrow ? 0 : SQUARE_SIZE * 4) + TEXT_FIELD_PADDING / 2,
				y + (narrow ? SQUARE_SIZE : 0) + TEXT_FIELD_PADDING / 2,
				Math.max(1, width - (narrow ? 0 : SQUARE_SIZE * 4) - TEXT_FIELD_PADDING));
	}

	public <T> DashboardList(@Nullable Callback onFind, @Nullable Callback onDrawArea, @Nullable Callback onEdit, @Nullable Runnable onSort, @Nullable Callback onAdd, @Nullable Callback onDelete, @Nullable Supplier<List<T>> getList, Supplier<String> getSearch, Consumer<String> setSearch) {
		this(onFind, onDrawArea, onEdit, onSort, onAdd, onDelete, getList, getSearch, setSearch, true);
	}

	public <T> DashboardList(@Nullable Callback onFind, @Nullable Callback onDrawArea, @Nullable Callback onEdit, @Nullable Runnable onSort, @Nullable Callback onAdd, @Nullable Callback onDelete, @Nullable Supplier<List<T>> getList, Supplier<String> getSearch, Consumer<String> setSearch, boolean playSound) {
		this.getSearch = getSearch;
		this.setSearch = setSearch;
		textFieldSearch = new TextFieldWidgetExtension(0, 0, 0, SQUARE_SIZE, 256, TextCase.DEFAULT, null, TranslationProvider.GUI_MTR_SEARCH.getString());
		buttonPrevPage = TexturedButtonWidgetHelper.create(0, 0, 0, SQUARE_SIZE, new Identifier("textures/gui/sprites/mtr/icon_left.png"), new Identifier("textures/gui/sprites/mtr/icon_left_highlighted.png"), button -> setPage(page - 1));
		buttonNextPage = TexturedButtonWidgetHelper.create(0, 0, 0, SQUARE_SIZE, new Identifier("textures/gui/sprites/mtr/icon_right.png"), new Identifier("textures/gui/sprites/mtr/icon_right_highlighted.png"), button -> setPage(page + 1));
		buttonFind = new WidgetSilentImageButton(0, 0, 0, SQUARE_SIZE, new Identifier("textures/gui/sprites/mtr/icon_find.png"), new Identifier("textures/gui/sprites/mtr/icon_find_highlighted.png"), button -> onClick(onFind), playSound);
		buttonDrawArea = TexturedButtonWidgetHelper.create(0, 0, 0, SQUARE_SIZE, new Identifier("textures/gui/sprites/mtr/icon_draw_area.png"), new Identifier("textures/gui/sprites/mtr/icon_draw_area_highlighted.png"), button -> onClick(onDrawArea));
		buttonEdit = TexturedButtonWidgetHelper.create(0, 0, 0, SQUARE_SIZE, new Identifier("textures/gui/sprites/mtr/icon_edit.png"), new Identifier("textures/gui/sprites/mtr/icon_edit_highlighted.png"), button -> onClick(onEdit));
		buttonUp = TexturedButtonWidgetHelper.create(0, 0, 0, SQUARE_SIZE, new Identifier("textures/gui/sprites/mtr/icon_up.png"), new Identifier("textures/gui/sprites/mtr/icon_up_highlighted.png"), button -> {
			if (getList != null) {
				onUp(getList);
			}
			if (onSort != null) {
				onSort.run();
			}
		});
		buttonDown = TexturedButtonWidgetHelper.create(0, 0, 0, SQUARE_SIZE, new Identifier("textures/gui/sprites/mtr/icon_down.png"), new Identifier("textures/gui/sprites/mtr/icon_down_highlighted.png"), button -> {
			if (getList != null) {
				onDown(getList);
			}
			if (onSort != null) {
				onSort.run();
			}
		});
		buttonAdd = TexturedButtonWidgetHelper.create(0, 0, 0, SQUARE_SIZE, new Identifier("textures/gui/sprites/mtr/icon_add.png"), new Identifier("textures/gui/sprites/mtr/icon_add_highlighted.png"), button -> onClick(onAdd));
		buttonDelete = TexturedButtonWidgetHelper.create(0, 0, 0, SQUARE_SIZE, new Identifier("textures/gui/sprites/mtr/icon_delete.png"), new Identifier("textures/gui/sprites/mtr/icon_delete_highlighted.png"), button -> onClick(onDelete));
	}

	public void init(Consumer<ClickableWidget> addDrawableChild) {
		IDrawing.setPositionAndWidth(buttonPrevPage, x, y + TEXT_FIELD_PADDING / 2, SQUARE_SIZE);
		IDrawing.setPositionAndWidth(buttonNextPage, x + SQUARE_SIZE * 3, y + TEXT_FIELD_PADDING / 2, SQUARE_SIZE);
		positionSearch();

		textFieldSearch.setChangedListener2(setSearch);
		textFieldSearch.setText2(getSearch.get());

		buttonFind.visible = false;
		buttonDrawArea.visible = false;
		buttonEdit.visible = false;
		buttonUp.visible = false;
		buttonDown.visible = false;
		buttonAdd.visible = false;
		buttonDelete.visible = false;

		addDrawableChild.accept(new ClickableWidget(buttonPrevPage));
		addDrawableChild.accept(new ClickableWidget(buttonNextPage));

		addDrawableChild.accept(new ClickableWidget(buttonFind));
		addDrawableChild.accept(new ClickableWidget(buttonDrawArea));
		addDrawableChild.accept(new ClickableWidget(buttonEdit));
		addDrawableChild.accept(new ClickableWidget(buttonUp));
		addDrawableChild.accept(new ClickableWidget(buttonDown));
		addDrawableChild.accept(new ClickableWidget(buttonAdd));
		addDrawableChild.accept(new ClickableWidget(buttonDelete));

		addDrawableChild.accept(new ClickableWidget(textFieldSearch));
	}

	public void setVisible(boolean visible) {
		this.visible = visible;
		textFieldSearch.visible = visible;
		if (!visible) mouseMoved(-1, -1);
		setPage(page);
	}

	public void tick() {
		if (!visible) return;
		textFieldSearch.tick2();
		buttonPrevPage.setX2(x);
		buttonNextPage.setX2(x + SQUARE_SIZE * 3);
		positionSearch();

		if (!lastSearch.equals(textFieldSearch.getText2().toLowerCase(Locale.ROOT))) rebuildRows();
		else {
			totalPages = Math.max(1, (visibleRows.size() + itemsToShow() - 1) / itemsToShow());
			setPage(page);
		}
	}

	private void rebuildRows() {
		lastSearch = textFieldSearch.getText2().toLowerCase(Locale.ROOT);
		visibleRows = DashboardRouteGroups.rows(dataSorted, lastSearch, groupRoutes, expandedRouteGroups);
		final int dataSize = visibleRows.size();
		totalPages = Math.max(1, (dataSize + itemsToShow() - 1) / itemsToShow());
		setPage(page);
	}

	public void setData(ObjectSet<DashboardListItem> dataSet, boolean hasFind, boolean hasDrawArea, boolean hasEdit, boolean hasSort, boolean hasAdd, boolean hasDelete) {
		ObjectArrayList<DashboardListItem> dataList = new ObjectArrayList<>(dataSet);
		Collections.sort(dataList);
		setData(dataList, hasFind, hasDrawArea, hasEdit, hasSort, hasAdd, hasDelete);
	}

	public void setData(ObjectArrayList<DashboardListItem> dataList, boolean hasFind, boolean hasDrawArea, boolean hasEdit, boolean hasSort, boolean hasAdd, boolean hasDelete) {
		dataSorted = new ObjectArrayList<>(dataList);
		// Ordered route instructions must keep their exact sequence.
		groupRoutes = !hasSort && dataList.stream().allMatch(item -> item.data instanceof Route);
		this.hasFind = hasFind;
		final boolean hasPermission = MinecraftClientData.hasPermission();
		this.hasDrawArea = hasPermission && hasDrawArea;
		this.hasEdit = hasPermission && hasEdit;
		this.hasSort = hasPermission && hasSort;
		this.hasAdd = hasPermission && hasAdd;
		this.hasDelete = hasPermission && hasDelete;
		rebuildRows();
	}

	public void render(GraphicsHolder graphicsHolder) {
		render(graphicsHolder, true);
	}

	public void render(GraphicsHolder graphicsHolder, boolean formatted) {
		if (!visible) return;
		graphicsHolder.drawCenteredText(String.format("%s/%s", page + 1, totalPages), x + SQUARE_SIZE * 2, y + TEXT_PADDING + TEXT_FIELD_PADDING / 2, ARGB_WHITE);
		final int itemsToShow = itemsToShow();
		for (int i = 0; i < itemsToShow; i++) {
			if (i + itemsToShow * page < visibleRows.size()) {
				final int drawY = SQUARE_SIZE * i + TEXT_PADDING + topOffset();
				final DashboardRouteGroups.Row row = visibleRows.get(i + itemsToShow * page);
				final DashboardListItem data = dataSorted.get(row.dataIndex());
				final int indent = row.group() != null && !row.isHeader() ? TEXT_HEIGHT : 0;

				final GuiDrawing guiDrawing = new GuiDrawing(graphicsHolder);
				guiDrawing.beginDrawingRectangle();
				if (row.isHeader()) {
					guiDrawing.drawRectangle(x, y + drawY - TEXT_PADDING, x + width, y + drawY - TEXT_PADDING + SQUARE_SIZE,
							i == hoverIndex ? 0xFF555555 : 0xFF333333);
				}
				guiDrawing.drawRectangle(x + TEXT_PADDING + indent, y + drawY, x + TEXT_PADDING + TEXT_HEIGHT + indent, y + drawY + TEXT_HEIGHT, ARGB_BLACK | data.getColor(formatted));
				guiDrawing.finishDrawingRectangle();

				final String name = row.isHeader()
						? (expandedRouteGroups.contains(row.group()) ? "▼ " : "▶ ") + row.group() + " (" + row.groupSize() + ")"
						: row.group() == null ? data.getName(formatted) : DashboardRouteGroups.childName(data.getName(formatted));
				final String drawString = IGui.formatStationName(name);
				final int textStart = TEXT_PADDING * 2 + TEXT_HEIGHT + indent;
				final int textWidth = GraphicsHolder.getTextWidth(drawString);
				final int availableSpace = Math.max(1, width - textStart);
				graphicsHolder.push();
				graphicsHolder.translate(x + textStart, 0, 0);
				if (textWidth > availableSpace) graphicsHolder.scale((float) availableSpace / textWidth, 1, 1);
				graphicsHolder.drawText(drawString, 0, y + drawY, ARGB_WHITE, false, GraphicsHolder.getDefaultLight());
				graphicsHolder.pop();
			}
		}
	}

	public void mouseMoved(double mouseX, double mouseY) {
		lastMouseX = mouseX;
		lastMouseY = mouseY;
		hoverIndex = -1;
		buttonFind.visible = false;
		buttonDrawArea.visible = false;
		buttonEdit.visible = false;
		buttonUp.visible = false;
		buttonDown.visible = false;
		buttonAdd.visible = false;
		buttonDelete.visible = false;

		if (visible && mouseX >= x && mouseX < x + width && mouseY >= y + topOffset() && mouseY < y + topOffset() + SQUARE_SIZE * itemsToShow()) {
			hoverIndex = ((int) mouseY - y - topOffset()) / SQUARE_SIZE;
			final int dataSize = visibleRows.size();
			final int itemsToShow = itemsToShow();
			final boolean hasSortFiltered = hasSort && dataSize == dataSorted.size();
			if (hoverIndex >= 0 && hoverIndex + page * itemsToShow < dataSize && !visibleRows.get(hoverIndex + page * itemsToShow).isHeader()) {
				buttonFind.visible = hasFind;
				buttonDrawArea.visible = hasDrawArea;
				buttonEdit.visible = hasEdit;
				buttonUp.visible = hasSortFiltered;
				buttonDown.visible = hasSortFiltered;
				buttonAdd.visible = hasAdd;
				buttonDelete.visible = hasDelete;

				buttonUp.active = hoverIndex + itemsToShow * page > 0;
				buttonDown.active = hoverIndex + itemsToShow * page < dataSize - 1;

				final int renderOffset = y + hoverIndex * SQUARE_SIZE + topOffset();
				IDrawing.setPositionAndWidth(buttonFind, x + width - SQUARE_SIZE * (1 + (hasDelete ? 1 : 0) + (hasAdd ? 1 : 0) + (hasSortFiltered ? 2 : 0) + (hasEdit ? 1 : 0) + (hasDrawArea ? 1 : 0)), renderOffset, SQUARE_SIZE);
				IDrawing.setPositionAndWidth(buttonDrawArea, x + width - SQUARE_SIZE * (1 + (hasDelete ? 1 : 0) + (hasAdd ? 1 : 0) + (hasSortFiltered ? 2 : 0) + (hasEdit ? 1 : 0)), renderOffset, SQUARE_SIZE);
				IDrawing.setPositionAndWidth(buttonEdit, x + width - SQUARE_SIZE * (1 + (hasDelete ? 1 : 0) + (hasAdd ? 1 : 0) + (hasSortFiltered ? 2 : 0)), renderOffset, SQUARE_SIZE);
				IDrawing.setPositionAndWidth(buttonUp, x + width - SQUARE_SIZE * (2 + (hasDelete ? 1 : 0) + (hasAdd ? 1 : 0)), renderOffset, SQUARE_SIZE);
				IDrawing.setPositionAndWidth(buttonDown, x + width - SQUARE_SIZE * (1 + (hasDelete ? 1 : 0) + (hasAdd ? 1 : 0)), renderOffset, SQUARE_SIZE);
				IDrawing.setPositionAndWidth(buttonAdd, x + width - SQUARE_SIZE * (1 + (hasDelete ? 1 : 0)), renderOffset, SQUARE_SIZE);
				IDrawing.setPositionAndWidth(buttonDelete, x + width - SQUARE_SIZE, renderOffset, SQUARE_SIZE);
			}
		}
	}

	public boolean mouseClicked(double mouseX, double mouseY, int button) {
		if (button != 0) return false;
		mouseMoved(mouseX, mouseY);
		if (hoverIndex < 0) return false;
		final int index = hoverIndex + page * itemsToShow();
		if (index >= visibleRows.size()) return false;
		final DashboardRouteGroups.Row row = visibleRows.get(index);
		if (!row.isHeader()) return false;
		if (!expandedRouteGroups.add(row.group())) expandedRouteGroups.remove(row.group());
		rebuildRows();
		return true;
	}

	public void mouseScrolled(double mouseX, double mouseY, double amount) {
		if (visible && mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height) {
			setPage(page + (int) Math.signum(-amount));
		}
	}

	public void clearSearch() {
		textFieldSearch.setText2("");
	}

	public DashboardListItem getHoverItem() {
		final int index = getHoverItemIndex();
		return index < 0 || index >= dataSorted.size() ? null : dataSorted.get(index);
	}

	public int getHoverItemIndex() {
		if (hoverIndex < 0) return -1;
		final int index = hoverIndex + itemsToShow() * page;
		if (index >= visibleRows.size()) return -1;
		final DashboardRouteGroups.Row row = visibleRows.get(index);
		return row.isHeader() ? -1 : row.dataIndex();
	}

	private void setPage(int newPage) {
		page = MathHelper.clamp(newPage, 0, Math.max(0, totalPages - 1));
		buttonPrevPage.visible = visible && page > 0;
		buttonNextPage.visible = visible && page < totalPages - 1;
		mouseMoved(lastMouseX, lastMouseY);
	}

	private void onClick(@Nullable Callback onClick) {
		final int index = getHoverItemIndex();
		if (index >= 0 && index < dataSorted.size() && onClick != null) {
			onClick.accept(dataSorted.get(index), index);
		}
	}

	private <T> void onUp(Supplier<List<T>> getList) {
		if (textFieldSearch.getText2().isEmpty()) {
			final int index = hoverIndex + itemsToShow() * page;
			final List<T> list = getList.get();
			if (Screen.hasShiftDown()) {
				list.add(0, list.remove(index));
			} else {
				final T aboveItem = list.get(index - 1);
				final T thisItem = list.get(index);
				list.set(index - 1, thisItem);
				list.set(index, aboveItem);
			}
		}
	}

	private <T> void onDown(Supplier<List<T>> getList) {
		if (textFieldSearch.getText2().isEmpty()) {
			final int index = hoverIndex + itemsToShow() * page;
			final List<T> list = getList.get();
			if (Screen.hasShiftDown()) {
				list.add(list.remove(index));
			} else {
				final T thisItem = list.get(index);
				final T belowItem = list.get(index + 1);
				list.set(index, belowItem);
				list.set(index + 1, thisItem);
			}
		}
	}

	private int itemsToShow() {
		return Math.max(1, (height - topOffset()) / SQUARE_SIZE);
	}

	@FunctionalInterface
	public interface Callback {
		void accept(DashboardListItem dashboardListItem, int index);
	}
}
