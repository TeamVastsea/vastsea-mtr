package org.mtr.mod.screen;

import net.minecraft.client.gui.screens.Screen;
import org.mtr.mod.packet.PacketNetwork;

import gg.essential.elementa.components.ScrollComponent;
import gg.essential.elementa.components.UIBlock;
import gg.essential.elementa.components.UIContainer;
import gg.essential.elementa.components.UIWrappedText;
import gg.essential.elementa.components.input.UITextInput;
import gg.essential.elementa.constraints.*;
import kotlin.Unit;
import org.mtr.core.data.Siding;
import org.mtr.core.data.VehicleCar;
import org.mtr.core.operation.UpdateDataRequest;
import org.mtr.libraries.com.google.gson.JsonObject;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.ObjectArrayList;
import org.mtr.mod.Icons;
import org.mtr.mod.Init;
import org.mtr.mod.InitClient;
import org.mtr.mod.client.CustomResourceLoader;
import org.mtr.mod.client.MinecraftClientData;
import org.mtr.mod.generated.lang.TranslationProvider;
import org.mtr.mod.packet.PacketUpdateData;
import org.mtr.mod.resource.VehicleResource;

import java.awt.Color;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;

public class VehicleSelectorScreen extends ElementaFormScreen implements Icons {

	private final Siding siding;
	private final ObjectArrayList<VehicleCar> selectedCars, originalCars, lastValidCars;
	private final Set<String> expandedFamilies = new HashSet<>();
	private final Map<String, Set<String>> selectedTags = new TreeMap<>();
	private static final Map<String, String> WIKIPEDIA_ARTICLES = new ConcurrentHashMap<>();
	private ScrollComponent filterRows, availableRows, selectedRows;
	private UITextInput filterSearch, availableSearch, selectedSearch;
	private UIWrappedText detailText;
	private VehicleResource hoveredVehicle;
	private boolean refreshLists;

	public VehicleSelectorScreen(Siding siding, Screen previousScreen) {
		super(previousScreen);
		this.siding = siding;
		selectedCars = new ObjectArrayList<>(siding.getVehicleCars());
		originalCars = new ObjectArrayList<>(selectedCars);
		lastValidCars = new ObjectArrayList<>(selectedCars);
	}

	@Override
	protected boolean inventoryStyle() {
		return false;
	}

	@Override
	protected void buildForm() {
		final UIContainer page = addFullPage();
		final UIContainer filters = column(page);
		label(filters, tr("gui.mtr.filters"));
		filterSearch = search(filters);
		button(filters, tr("gui.mtr.clear_filters"), () -> {
			selectedTags.clear();
			filterSearch.setText("");
			availableSearch.setText("");
			refreshLists = true;
		});
		final UIContainer filterArea = new UIContainer();
		filterArea.setChildOf(filters).setY(new SiblingConstraint(4)).setWidth(new RelativeConstraint()).setHeight(new RelativeConstraint(0.5F));
		filterRows = scrollPanel(filterArea);
		final UIContainer details = new UIContainer();
		details.setChildOf(filters).setY(new SiblingConstraint(4)).setWidth(new RelativeConstraint()).setHeight(new FillConstraint(false));
		detailText = label(scrollPanel(details), "");

		final UIContainer available = column(page);
		label(available, TranslationProvider.GUI_MTR_AVAILABLE.getString());
		availableSearch = search(available);
		availableRows = scrollPanel(available);

		final UIContainer selected = column(page);
		label(selected, TranslationProvider.GUI_MTR_SELECTED.getString());
		selectedSearch = search(selected);
		button(selected, TranslationProvider.GUI_MTR_DUPLICATE_VEHICLE_CARS.getString(), this::duplicate);
		selectedRows = scrollPanel(selected);
		updateLists();
	}

	private UIContainer column(UIContainer page) {
		final UIContainer column = new UIContainer();
		column.setChildOf(page).setX(new SiblingConstraint(4)).setWidth(new RelativeConstraint(0.32F)).setHeight(new RelativeConstraint());
		return column;
	}

	private UITextInput search(UIContainer column) {
		final UITextInput input = field(column, "", TranslationProvider.GUI_MTR_SEARCH.getString());
		input.onUpdate(text -> {
			refreshLists = true;
			return Unit.INSTANCE;
		});
		return input;
	}

	private void duplicate() {
		if (!MinecraftClientData.hasPermission()) return;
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
	}

	@Override
	public void tick() {
		if (refreshLists) {
			refreshLists = false;
			updateLists();
		}
		if (hoveredVehicle != null) {
			final String article = hoveredVehicle.getWikipediaArticle().isEmpty() ? "" : fetchWikipediaArticle(hoveredVehicle.getWikipediaArticle());
			final String text = hoveredVehicle.getName().getString() + "\n" +
					TranslationProvider.GUI_MTR_VEHICLE_LENGTH.getString(hoveredVehicle.getLength()) + "\n" +
					hoveredVehicle.getDescription().getString().replace('|', '\n') + "\n" + article;
			if (!text.equals(detailText.getText())) detailText.setText(text);
		}
	}

	@Override
	public void onClose() {
		if (MinecraftClientData.hasPermission() && !selectedCars.equals(originalCars) && fitsFormation(selectedCars)) {
			siding.setVehicleCars(selectedCars);
			PacketNetwork.Client.sendPacketToServer(new PacketUpdateData(new UpdateDataRequest(MinecraftClientData.getDashboardInstance()).addSiding(siding)));
		}
		super.onClose();
	}

	private void updateLists() {
		filterRows.clearChildren();
		availableRows.clearChildren();
		selectedRows.clearChildren();
		final Map<String, Set<String>> matchingIds = new TreeMap<>();
		final Map<String, String> families = new HashMap<>();
		CustomResourceLoader.getVehicleTags(siding.getTransportMode()).forEach((category, values) -> values.forEach((value, ids) -> {
			final boolean selected = selectedTags.getOrDefault(category, Collections.emptySet()).contains(value);
			if (selected) matchingIds.computeIfAbsent(category, key -> new HashSet<>()).addAll(ids);
			if (category.equals("family")) ids.forEach(id -> families.putIfAbsent(id, value));
			final String text = translateTag("category", category) + ": " + translateTag(category, value);
			if (!matches(filterSearch, text + " " + category + ":" + value)) return;
			final UIContainer row = row(filterRows);
			listLabel(row, (selected ? "✓ " : "") + text, selected ? 0x4CAF50 : 0x666666, 0.8F);
			buttonIn(row, selected ? "×" : "+", 0.2F, () -> {
				final Set<String> tags = selectedTags.computeIfAbsent(category, key -> new HashSet<>());
				if (!tags.add(value)) tags.remove(value);
				if (tags.isEmpty()) selectedTags.remove(category);
				refreshLists = true;
			});
		}));

		// Group the complete catalog first. Filtering changes the visible children,
		// never whether a family is grouped or whether it is expanded.
		final Map<String, List<VehicleResource>> groups = new TreeMap<>();
		final List<VehicleResource> ungrouped = new ArrayList<>();
		final Predicate<VehicleResource> visible = resource ->
				matchingIds.values().stream().allMatch(ids -> ids.contains(resource.getId())) &&
				matches(availableSearch, resource.getName().getString() + " " + resource.getId());
		CustomResourceLoader.iterateVehicles(siding.getTransportMode(), resource -> {
			final String family = families.get(resource.getId());
			if (family == null) {
				if (visible.test(resource)) ungrouped.add(resource);
			} else {
				groups.computeIfAbsent(family, key -> new ArrayList<>()).add(resource);
			}
		});
		final Comparator<VehicleResource> order = Comparator.comparing(resource -> resource.getName().getString());
		ungrouped.sort(order);
		ungrouped.forEach(this::availableRow);
		groups.forEach((family, familyMembers) -> {
			final List<VehicleResource> members = new ArrayList<>();
			for (VehicleResource resource : familyMembers) {
				if (visible.test(resource)) members.add(resource);
			}
			if (members.isEmpty()) return;
			if (familyMembers.size() > 1) {
				final boolean expanded = expandedFamilies.contains(family);
				button(availableRows, (expanded ? "▼ " : "▶ ") + translateTag("family", family) + " (" + members.size() + ")", () -> {
					if (!expandedFamilies.add(family)) expandedFamilies.remove(family);
					refreshLists = true;
				});
				if (!expanded) return;
			}
			members.sort(order);
			members.forEach(this::availableRow);
		});

		for (int i = 0; i < selectedCars.size(); i++) {
			final int index = i;
			final VehicleCar car = selectedCars.get(i);
			final String[] name = {car.getVehicleId()};
			final int[] color = {0x666666};
			CustomResourceLoader.getVehicleById(siding.getTransportMode(), car.getVehicleId(), resource -> {
				name[0] = resource.left().getName().getString();
				color[0] = resource.left().getColor();
			});
			if (!matches(selectedSearch, name[0] + " " + car.getVehicleId())) continue;
			final UIContainer row = row(selectedRows);
			listLabel(row, name[0], color[0], 0.55F);
			buttonIn(row, "↑", 0.15F, () -> move(index, -1));
			buttonIn(row, "↓", 0.15F, () -> move(index, 1));
			buttonIn(row, "×", 0.15F, () -> {
				if (MinecraftClientData.hasPermission()) {
					selectedCars.remove(index);
					acceptFormation();
				}
			});
		}
	}

	private void availableRow(VehicleResource resource) {
		final UIContainer row = row(availableRows);
		final VehicleCar car = toCar(resource);
		final boolean fits = canAppend(car);
		final String name = resource.getName().getString();
		listLabel(row, (fits ? "" : WARNING + " ") + name, resource.getColor(), 0.8F);
		row.onMouseEnterRunnable(() -> hoveredVehicle = resource);
		buttonIn(row, "+", 0.2F, () -> {
			if (MinecraftClientData.hasPermission() && canAppend(car)) {
				selectedCars.add(car);
				acceptFormation();
			}
		}).setEnabled(fits && MinecraftClientData.hasPermission());
	}

	private void listLabel(UIContainer row, String text, int color, float width) {
		final UIContainer content = new UIContainer();
		content.setChildOf(row).setWidth(new RelativeConstraint(width)).setHeight(new RelativeConstraint());
		new UIBlock(new Color(color & 0xFFFFFF)).setChildOf(content).setX(new PixelConstraint(2)).setY(new CenterConstraint()).setWidth(new PixelConstraint(8)).setHeight(new PixelConstraint(8));
		new UIWrappedText(text, true, null, false, true).setChildOf(content).setX(new PixelConstraint(14)).setY(new CenterConstraint())
				.setWidth(new SubtractiveConstraint(new RelativeConstraint(), new PixelConstraint(16))).setHeight(new PixelConstraint(19)).setTextScale(new PixelConstraint(0.78F)).setColor(Color.WHITE);
	}

	private static boolean matches(UITextInput search, String text) {
		return text.toLowerCase(Locale.ROOT).contains(search.getText().toLowerCase(Locale.ROOT));
	}

	private void move(int index, int offset) {
		final int target = index + offset;
		if (MinecraftClientData.hasPermission() && target >= 0 && target < selectedCars.size()) {
			Collections.swap(selectedCars, index, target);
			acceptFormation();
		}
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
		refreshLists = true;
	}

	private boolean canAppend(VehicleCar car) {
		if (selectedCars.size() >= siding.getTransportMode().maxLength) return false;
		double length = 0;
		for (int i = 0; i < selectedCars.size(); i++) length += selectedCars.get(i).getTotalLength(i == 0, false);
		return length + car.getTotalLength(selectedCars.isEmpty(), true) <= siding.getRailLength();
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
		final String translated = tr(key);
		return translated.equals(key) ? value : translated;
	}

}
