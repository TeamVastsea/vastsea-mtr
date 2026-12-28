package org.mtr.mod.screen;

import org.mtr.core.data.Siding;
import org.mtr.core.data.VehicleCar;
import org.mtr.core.operation.UpdateDataRequest;
import org.mtr.libraries.com.google.gson.JsonObject;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.ObjectArrayList;
import org.mtr.mapping.holder.ClickableWidget;
import org.mtr.mapping.holder.MutableText;
import org.mtr.mapping.holder.OrderedText;
import org.mtr.mapping.mapper.ButtonWidgetExtension;
import org.mtr.mapping.mapper.GraphicsHolder;
import org.mtr.mapping.mapper.ScreenExtension;
import org.mtr.mapping.mapper.TextHelper;
import org.mtr.mod.Icons;
import org.mtr.mod.Init;
import org.mtr.mod.InitClient;
import org.mtr.mod.client.CustomResourceLoader;
import org.mtr.mod.client.IDrawing;
import org.mtr.mod.client.MinecraftClientData;
import org.mtr.mod.data.IGui;
import org.mtr.mod.generated.lang.TranslationProvider;
import org.mtr.mod.packet.PacketUpdateData;
import org.mtr.mod.resource.VehicleResource;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CompletableFuture;

public class VehicleSelectorScreen extends MTRScreenBase implements Icons, IGui {

	private final Siding siding;
	private final ObjectArrayList<VehicleCar> selectedCars;
	private final ObjectArrayList<VehicleCar> originalCars;
	private final ObjectArrayList<VehicleCar> lastValidCars;
	private final Set<String> expandedFamilies = new HashSet<>();
	private String appliedSearch = "";
	private final Map<String, Set<String>> selectedTags = new TreeMap<>();
	private final DashboardList filtersList;
	private final DashboardList availableList;
	private final DashboardList selectedList;
	private final ButtonWidgetExtension buttonDone, buttonDuplicate, buttonClearFilters;
	private String filterSearch = "", availableSearch = "", selectedSearch = "";
	private static final Map<String, String> WIKIPEDIA_ARTICLES = new ConcurrentHashMap<>();

	public VehicleSelectorScreen(Siding siding, ScreenExtension previousScreenExtension) {
		super(previousScreenExtension);
		this.siding = siding;
		selectedCars = new ObjectArrayList<>(siding.getVehicleCars());
		originalCars = new ObjectArrayList<>(selectedCars);
		lastValidCars = new ObjectArrayList<>(selectedCars);
		filtersList = new DashboardList(null, null, null, null, (item, index) -> {
			final TagItem tag = (TagItem) item;
			final Set<String> values = selectedTags.computeIfAbsent(tag.category, key -> new TreeSet<>());
			if (!values.add(tag.value)) values.remove(tag.value);
			if (values.isEmpty()) selectedTags.remove(tag.category);
			updateLists();
		}, null, null, () -> filterSearch, text -> filterSearch = text);
		availableList = new DashboardList(null, null, null, null, (item, index) -> {
			if (item instanceof FamilyItem) {
				final String family = ((FamilyItem) item).family;
				if (!expandedFamilies.add(family)) expandedFamilies.remove(family);
				updateLists();
				return;
			}
			final VehicleCar car = toCar(((VehicleItem) item).resource);
			if (canAppend(car)) {
				selectedCars.add(car);
				acceptFormation();
			}
		}, null, null, () -> availableSearch, text -> availableSearch = text);
		selectedList = new DashboardList(null, null, null, this::acceptFormation, null, (item, index) -> {
			selectedCars.remove(index);
			acceptFormation();
		}, () -> selectedCars, () -> selectedSearch, text -> selectedSearch = text);
		buttonDone = new ButtonWidgetExtension(0, 0, 0, SQUARE_SIZE, TextHelper.translatable("gui.done"), button -> onClose2());
		buttonDuplicate = new ButtonWidgetExtension(0, 0, 0, SQUARE_SIZE, TranslationProvider.GUI_MTR_DUPLICATE_VEHICLE_CARS.getMutableText(), button -> {
			final ObjectArrayList<VehicleCar> original = new ObjectArrayList<>(selectedCars);
			boolean fits = !original.isEmpty();
			while (fits) {
				for (VehicleCar car : original) {
					if (!canAppend(car)) {
						fits = false;
						break;
					}
					selectedCars.add(car);
				}
			}
			acceptFormation();
		});
		buttonClearFilters = new ButtonWidgetExtension(0, 0, 0, SQUARE_SIZE, TextHelper.translatable("gui.mtr.clear_filters"), button -> {
			selectedTags.clear();
			filtersList.clearSearch();
			updateLists();
		});
	}

	@Override
	protected void init2() {
		super.init2();
		final int column = width / 3;
		final int listHeight = height - SQUARE_SIZE * 3;
		initList(filtersList, 0, column, Math.max(SQUARE_SIZE * 3, listHeight * 2 / 3));
		initList(availableList, column, column, listHeight);
		initList(selectedList, column * 2, width - column * 2, listHeight);
		IDrawing.setPositionAndWidth(buttonClearFilters, 0, height - SQUARE_SIZE, column);
		IDrawing.setPositionAndWidth(buttonDone, column, height - SQUARE_SIZE, column);
		IDrawing.setPositionAndWidth(buttonDuplicate, column * 2, height - SQUARE_SIZE, width - column * 2);
		addChild(new ClickableWidget(buttonClearFilters));
		addChild(new ClickableWidget(buttonDone));
		addChild(new ClickableWidget(buttonDuplicate));
		updateLists();
	}

	private void initList(DashboardList list, int x, int columnWidth, int listHeight) {
		list.x = x;
		list.y = SQUARE_SIZE;
		list.width = columnWidth;
		list.height = listHeight;
		list.init(this::addChild);
	}

	@Override
	public void tick2() {
		if (!appliedSearch.equals(availableSearch)) updateLists();
		filtersList.tick();
		availableList.tick();
		selectedList.tick();
	}

	@Override
	public void render(GraphicsHolder graphicsHolder, int mouseX, int mouseY, float delta) {
		renderBackground(graphicsHolder);
		mouseMoved2(mouseX, mouseY);
		final int column = width / 3;
		graphicsHolder.drawCenteredText(TextHelper.translatable("gui.mtr.filters"), column / 2, TEXT_PADDING, ARGB_WHITE);
		graphicsHolder.drawCenteredText(TranslationProvider.GUI_MTR_AVAILABLE.getMutableText(), column * 3 / 2, TEXT_PADDING, ARGB_WHITE);
		graphicsHolder.drawCenteredText(TranslationProvider.GUI_MTR_SELECTED.getMutableText(), column * 5 / 2, TEXT_PADDING, ARGB_WHITE);
		filtersList.render(graphicsHolder);
		availableList.render(graphicsHolder);
		selectedList.render(graphicsHolder);
		super.render(graphicsHolder, mouseX, mouseY, delta);
		final DashboardListItem hovered = availableList.getHoverItem();
		if (hovered instanceof VehicleItem) {
			final VehicleResource resource = ((VehicleItem) hovered).resource;
			int y = filtersList.y + filtersList.height + TEXT_PADDING;
			y = drawWrappedText(graphicsHolder, resource.getName(), y, ARGB_WHITE);
			y = drawWrappedText(graphicsHolder, TranslationProvider.GUI_MTR_VEHICLE_LENGTH.getMutableText(resource.getLength()), y, ARGB_WHITE);
			for (String line : resource.getDescription().getString().split("[|\\n]")) {
				y = drawWrappedText(graphicsHolder, TextHelper.literal(line), y, ARGB_LIGHT_GRAY);
			}
			if (!resource.getWikipediaArticle().isEmpty()) {
				drawWrappedText(graphicsHolder, TextHelper.literal(fetchWikipediaArticle(resource.getWikipediaArticle())), y, ARGB_LIGHT_GRAY);
			}
		}
	}

	@Override
	public void mouseMoved2(double mouseX, double mouseY) {
		filtersList.mouseMoved(mouseX, mouseY);
		availableList.mouseMoved(mouseX, mouseY);
		selectedList.mouseMoved(mouseX, mouseY);
	}

	@Override
	public boolean mouseScrolled2(double mouseX, double mouseY, double amount) {
		filtersList.mouseScrolled(mouseX, mouseY, amount);
		availableList.mouseScrolled(mouseX, mouseY, amount);
		selectedList.mouseScrolled(mouseX, mouseY, amount);
		return super.mouseScrolled2(mouseX, mouseY, amount);
	}

	@Override
	public boolean isPauseScreen2() {
		return false;
	}

	@Override
	public void onClose2() {
		if (MinecraftClientData.hasPermission() && !selectedCars.equals(originalCars) && fitsFormation(selectedCars)) {
			siding.setVehicleCars(selectedCars);
			InitClient.REGISTRY_CLIENT.sendPacketToServer(new PacketUpdateData(new UpdateDataRequest(MinecraftClientData.getDashboardInstance()).addSiding(siding)));
		}
		super.onClose2();
	}

	private boolean fitsFormation(List<VehicleCar> cars) {
		if (cars.size() > siding.getTransportMode().maxLength) return false;
		double length = 0;
		for (int i = 0; i < cars.size(); i++) {
			final VehicleCar car = cars.get(i);
			if (length + car.getTotalLength(i == 0, true) > siding.getRailLength()) return false;
			length += car.getTotalLength(i == 0, false);
		}
		return true;
	}

	private void acceptFormation() {
		if (fitsFormation(selectedCars)) {
			lastValidCars.clear();
			lastValidCars.addAll(selectedCars);
		} else {
			selectedCars.clear();
			selectedCars.addAll(lastValidCars);
		}
		updateLists();
	}

	private boolean canAppend(VehicleCar car) {
		if (selectedCars.size() >= siding.getTransportMode().maxLength) return false;
		double length = 0;
		for (int i = 0; i < selectedCars.size(); i++) length += selectedCars.get(i).getTotalLength(i == 0, false);
		return length + car.getTotalLength(selectedCars.isEmpty(), true) <= siding.getRailLength();
	}

	private void updateLists() {
		final ObjectArrayList<DashboardListItem> filters = new ObjectArrayList<>();
		final Map<String, Set<String>> matchingIds = new TreeMap<>();
		final Map<String, String> families = new HashMap<>();
		CustomResourceLoader.getVehicleTags(siding.getTransportMode()).forEach((category, values) -> values.forEach((value, ids) -> {
			final boolean selected = selectedTags.getOrDefault(category, Collections.emptySet()).contains(value);
			filters.add(new TagItem(filters.size(), category, value, selected));
			if (selected) matchingIds.computeIfAbsent(category, key -> new HashSet<>()).addAll(ids);
			if (category.equals("family")) ids.forEach(id -> families.putIfAbsent(id, value));
		}));
		filtersList.setData(filters, false, false, false, false, true, false);
		appliedSearch = availableSearch;
		final ObjectArrayList<DashboardListItem> available = new ObjectArrayList<>();
		final Map<String, ObjectArrayList<VehicleItem>> grouped = new TreeMap<>();
		CustomResourceLoader.iterateVehicles(siding.getTransportMode(), resource -> {
			if (matchingIds.values().stream().allMatch(ids -> ids.contains(resource.getId()))) {
				final String family = families.get(resource.getId());
				final String name = (family == null ? "" : translateTag("family", family) + " / ") + resource.getName().getString();
				final VehicleItem item = new VehicleItem(available.size(), name, family, resource, canAppend(toCar(resource)));
				if (family == null) {
					available.add(item);
				} else {
					grouped.computeIfAbsent(family, key -> new ObjectArrayList<>()).add(item);
				}
			}
		});
		Collections.sort(available);
		grouped.forEach((family, members) -> {
			Collections.sort(members);
			if (members.size() == 1 || !availableSearch.isEmpty()) {
				available.addAll(members);
			} else {
				final boolean expanded = expandedFamilies.contains(family);
				available.add(new FamilyItem(family, members.size(), members.get(0).resource.getColor(), expanded));
				if (expanded) available.addAll(members);
			}
		});
		availableList.setData(available, false, false, false, false, true, false);
		final ObjectArrayList<DashboardListItem> selected = new ObjectArrayList<>();
		for (int i = 0; i < selectedCars.size(); i++) {
			final VehicleCar car = selectedCars.get(i);
			final int index = i;
			CustomResourceLoader.getVehicleById(siding.getTransportMode(), car.getVehicleId(), pair -> selected.add(new DashboardListItem(index, pair.left().getName().getString(), pair.left().getColor())));
			if (selected.size() == index) selected.add(new DashboardListItem(index, car.getVehicleId(), ARGB_GRAY));
		}
		selectedList.setData(selected, false, false, false, true, false, true);
		filtersList.tick();
		availableList.tick();
		selectedList.tick();
	}

	private int drawWrappedText(GraphicsHolder graphicsHolder, MutableText text, int y, int color) {
		for (OrderedText line : GraphicsHolder.wrapLines(text, Math.max(1, width / 3 - TEXT_PADDING * 2))) {
			if (y + TEXT_HEIGHT >= height - SQUARE_SIZE) break;
			graphicsHolder.drawText(line, TEXT_PADDING, y, color, false, GraphicsHolder.getDefaultLight());
			y += LINE_HEIGHT;
		}
		return y;
	}

	private static VehicleCar toCar(VehicleResource resource) {
		return new VehicleCar(resource.getId(), resource.getLength(), resource.getWidth(), resource.getBogie1Position(), resource.getBogie2Position(), resource.getCouplingPadding1(), resource.getCouplingPadding2());
	}

	private static String fetchWikipediaArticle(String wikipediaArticle) {
		final String result = WIKIPEDIA_ARTICLES.putIfAbsent(wikipediaArticle, "");
		if (result == null) {
			CompletableFuture.runAsync(() -> Init.openConnectionSafeJson("https://en.wikipedia.org/w/api.php?format=json&action=query&prop=extracts&explaintext&exintro&titles=" + wikipediaArticle, jsonElement -> {
				final JsonObject pagesObject = jsonElement.getAsJsonObject().getAsJsonObject("query").getAsJsonObject("pages");
				pagesObject.entrySet().stream().findFirst().ifPresent(entry -> WIKIPEDIA_ARTICLES.put(wikipediaArticle, pagesObject.getAsJsonObject(entry.getKey()).get("extract").getAsString()));
			}));
			return "";
		} else {
			return result;
		}
	}

	private static String translateTag(String category, String value) {
		final String key = "gui.mtr.vehicle_tag." + category.toLowerCase(Locale.ROOT) + "." + value.toLowerCase(Locale.ROOT);
		final String translated = TextHelper.translatable(key).getString();
		return translated.equals(key) ? value : translated;
	}

	private static class TagItem extends DashboardListItem {
		private final String category, value;

		private TagItem(long id, String category, String value, boolean selected) {
			super(id, (selected ? "✓ " : "") + translateTag("category", category) + ": " + translateTag(category, value), selected ? 0x4CAF50 : ARGB_GRAY);
			this.category = category;
			this.value = value;
		}

		@Override
		public String getSearchText() {
			return super.getSearchText() + " " + category + ":" + value;
		}
	}

	private static class FamilyItem extends DashboardListItem {
		private final String family;

		private FamilyItem(String family, int count, int color, boolean expanded) {
			super(-1, (expanded ? "▼ " : "▶ ") + translateTag("family", family) + " (" + count + ")", color);
			this.family = family;
		}

		@Override
		public String getSearchText() {
			return super.getSearchText() + " " + family;
		}
	}

	private static class VehicleItem extends DashboardListItem {
		private final VehicleResource resource;
		private final String family;

		private VehicleItem(long id, String name, String family, VehicleResource resource, boolean fits) {
			super(id, (fits ? "" : WARNING + " ") + name, resource.getColor());
			this.resource = resource;
			this.family = family == null ? "" : family;
		}

		@Override
		public String getSearchText() {
			return super.getSearchText() + " " + family + " " + resource.getId();
		}
	}
}
