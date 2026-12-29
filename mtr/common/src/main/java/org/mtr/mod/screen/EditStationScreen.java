package org.mtr.mod.screen;

import net.minecraft.client.gui.screens.Screen;
import org.mtr.mod.packet.PacketNetwork;

import gg.essential.elementa.components.ScrollComponent;
import gg.essential.elementa.components.UIContainer;
import gg.essential.elementa.components.input.UITextInput;
import kotlin.Unit;
import org.mtr.core.data.Station;
import org.mtr.core.data.StationExit;
import org.mtr.core.operation.UpdateDataRequest;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.ObjectArrayList;
import org.mtr.mod.InitClient;
import org.mtr.mod.client.MinecraftClientData;
import org.mtr.mod.generated.lang.TranslationProvider;
import org.mtr.mod.packet.PacketUpdateData;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

public class EditStationScreen extends EditNameColorScreenBase<Station> {

	private final List<ExitDraft> exits = new ArrayList<>();
	private final UITextInput[] zones = new UITextInput[3];
	private ScrollComponent exitsPage;
	private boolean refreshExits;

	public EditStationScreen(Station station, Screen previousScreen) {
		super(station, TranslationProvider.GUI_MTR_STATION_NAME, TranslationProvider.GUI_MTR_STATION_COLOR, previousScreen);
		for (StationExit exit : station.getExits()) exits.add(new ExitDraft(exit.getName(), exit.getDestinations()));
	}

	@Override
	protected void buildForm() {
		final ScrollComponent page = buildNameTab();
		label(page, TranslationProvider.GUI_MTR_ZONE.getString());
		final UIContainer row = row(page);
		zones[0] = fieldIn(row, String.valueOf(data.getZone1()), "1", 1F / 3);
		zones[1] = fieldIn(row, String.valueOf(data.getZone2()), "2", 1F / 3);
		zones[2] = fieldIn(row, String.valueOf(data.getZone3()), "3", 1F / 3);
		exitsPage = addTab(TranslationProvider.GUI_MTR_EXIT_PARENTS.getString(), EXITS_ICON);
		rebuildExits();
	}

	private void rebuildExits() {
		exitsPage.clearChildren();
		button(exitsPage, TranslationProvider.GUI_MTR_ADD_EXIT.getString(), () -> {
			exits.add(new ExitDraft("", Collections.emptyList()));
			refreshExits = true;
		});
		for (ExitDraft exit : exits) {
			final UIContainer exitRow = row(exitsPage);
			final UITextInput name = fieldIn(exitRow, exit.name, "A1", 0.75F);
			name.onUpdate(value -> {
				exit.name = value;
				return Unit.INSTANCE;
			});
			buttonIn(exitRow, tr("selectWorld.delete"), 0.25F, () -> {
				exits.remove(exit);
				refreshExits = true;
			});
			for (int i = 0; i < exit.destinations.size(); i++) {
				final int index = i;
				final UIContainer destinationRow = row(exitsPage);
				final UITextInput destination = fieldIn(destinationRow, exit.destinations.get(index), TranslationProvider.GUI_MTR_EXIT_DESTINATIONS.getString(), 0.64F);
				destination.onUpdate(value -> {
					exit.destinations.set(index, value);
					return Unit.INSTANCE;
				});
				buttonIn(destinationRow, "↑", 0.12F, () -> moveDestination(exit, index, -1));
				buttonIn(destinationRow, "↓", 0.12F, () -> moveDestination(exit, index, 1));
				buttonIn(destinationRow, "×", 0.12F, () -> {
					exit.destinations.remove(index);
					refreshExits = true;
				});
			}
			button(exitsPage, TranslationProvider.GUI_MTR_ADD_EXIT_DESTINATION.getString(), () -> {
				exit.destinations.add("");
				refreshExits = true;
			});
		}
	}

	private void moveDestination(ExitDraft exit, int index, int offset) {
		final int target = index + offset;
		if (target >= 0 && target < exit.destinations.size()) {
			Collections.swap(exit.destinations, index, target);
			refreshExits = true;
		}
	}

	@Override
	public void tick() {
		if (refreshExits) {
			refreshExits = false;
			rebuildExits();
		}
	}

	@Override
	protected void saveData() {
		super.saveData();
		if (zones[0] == null) return;
		data.setZone1(parseZone(zones[0]));
		data.setZone2(parseZone(zones[1]));
		data.setZone3(parseZone(zones[2]));
		final Object2ObjectOpenHashMap<String, StationExit> merged = new Object2ObjectOpenHashMap<>();
		final ObjectArrayList<StationExit> saved = new ObjectArrayList<>();
		for (ExitDraft draft : exits) {
			final String candidate = draft.name.trim().toUpperCase(Locale.ROOT);
			final String name = candidate.matches("[A-Z]{1,2}[0-9]{1,2}") ? candidate : draft.originalName;
			if (name.isEmpty()) continue;
			final StationExit exit = merged.computeIfAbsent(name, key -> {
				final StationExit newExit = new StationExit();
				newExit.setName(name);
				saved.add(newExit);
				return newExit;
			});
			draft.destinations.stream().filter(destination -> !destination.isEmpty()).forEach(exit.getDestinations()::add);
		}
		data.getExits().clear();
		data.getExits().addAll(saved);
		PacketNetwork.Client.sendPacketToServer(new PacketUpdateData(new UpdateDataRequest(MinecraftClientData.getDashboardInstance()).addStation(data)));
	}

	private static long parseZone(UITextInput input) {
		try {
			return Long.parseLong(input.getText());
		} catch (NumberFormatException ignored) {
			return 0;
		}
	}

	private static final class ExitDraft {
		private String name;
		private final String originalName;
		private final List<String> destinations;

		private ExitDraft(String name, List<String> destinations) {
			this.name = name;
			this.originalName = name;
			this.destinations = new ArrayList<>(destinations);
		}
	}

	public static ObjectArrayList<StationExit> getStationExits(Station station, boolean addExitParents) {
		final ObjectArrayList<StationExit> newExits = new ObjectArrayList<>();
		final ObjectArrayList<StationExit> exits = station.getExits();
		final Object2ObjectOpenHashMap<String, StationExit> addedParentExits = new Object2ObjectOpenHashMap<>();
		Collections.sort(exits);
		exits.forEach(exit -> {
			if (addExitParents) {
				final String parentExitName = exit.getName().substring(0, 1);
				if (!addedParentExits.containsKey(parentExitName)) {
					final StationExit newExit = new StationExit();
					newExit.setName(parentExitName);
					newExits.add(newExit);
					addedParentExits.put(parentExitName, newExit);
				}
				final StationExit parentExit = addedParentExits.get(parentExitName);
				if (parentExit != null && parentExit != exit) {
					parentExit.getDestinations().addAll(exit.getDestinations());
				}
			}
			newExits.add(exit);
		});
		return newExits;
	}

	public static ObjectArrayList<DashboardListItem> getExitsForDashboardList(ObjectArrayList<StationExit> exits) {
		return exits.stream().map(stationExit -> {
			final ObjectArrayList<String> destinations = stationExit.getDestinations();
			final String additional = destinations.size() > 1 ? String.format("|(+%s)", destinations.size() - 1) : "";
			return new DashboardListItem(serializeExit(stationExit.getName()), String.format("%s%s", stationExit.getName(), destinations.isEmpty() ? "" : String.format("|%s%s", destinations.get(0), additional)), 0);
		}).collect(Collectors.toCollection(ObjectArrayList::new));
	}

	public static String deserializeExit(long code) {
		final StringBuilder exit = new StringBuilder();
		long charCodes = code;
		while (charCodes > 0) {
			exit.insert(0, (char) (charCodes & 0xFF));
			charCodes = charCodes >> 8;
		}
		return exit.toString();
	}

	private static long serializeExit(String exitName) {
		final char[] characters = exitName.toCharArray();
		long code = 0;
		for (final char character : characters) {
			code = code << 8;
			code += character;
		}
		return code;
	}

}
