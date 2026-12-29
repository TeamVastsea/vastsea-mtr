package org.mtr.mod.screen;

import gg.essential.elementa.components.ScrollComponent;
import gg.essential.elementa.components.UIContainer;
import gg.essential.elementa.components.UIWrappedText;
import gg.essential.elementa.components.input.UITextInput;
import gg.essential.elementa.constraints.*;
import kotlin.Unit;
import org.apache.commons.lang3.StringUtils;
import org.mtr.core.data.*;
import org.mtr.core.operation.DepotOperationByIds;
import org.mtr.core.operation.UpdateDataRequest;
import org.mtr.core.tool.Utilities;
import org.mtr.libraries.it.unimi.dsi.fastutil.longs.Long2LongAVLTreeMap;
import org.mtr.libraries.it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.ObjectArrayList;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.ObjectImmutableList;
import org.mtr.mapping.holder.MinecraftClient;
import org.mtr.mapping.holder.MutableText;
import org.mtr.mapping.holder.Screen;
import org.mtr.mapping.mapper.ScreenExtension;
import org.mtr.mod.InitClient;
import org.mtr.mod.client.MinecraftClientData;
import org.mtr.mod.data.IGui;
import org.mtr.mod.generated.lang.TranslationProvider;
import org.mtr.mod.packet.PacketDepotClear;
import org.mtr.mod.packet.PacketTimetable;
import org.mtr.mod.packet.PacketDepotGenerate;
import org.mtr.mod.packet.PacketDepotInstantDeploy;
import org.mtr.mod.packet.PacketUpdateData;

import java.text.DateFormat;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;

public class EditDepotScreen extends EditNameColorScreenBase<Depot> implements Utilities {

	private final TransportMode mode;
	private final boolean showScheduleControls;
	private final UITextInput[] frequencies = new UITextInput[HOURS_PER_DAY];
	private UITextInput cruisingAltitude, departureInput, departureSearch;
	private UIWrappedText statusLabel;
	private CheckControl repeat;
	private Skin modeButton;
	private String timetableMode;
	private int timetableStatusTicks;
	private UIContainer gameTimeSchedule, realTimeSchedule, departureRows, resetSchedule, timetableEditorControls;
	private int departurePage;
	private static final int DEPARTURES_PER_PAGE = 24;
	private static final Long2LongAVLTreeMap DEPOT_GENERATION_START_TIME = new Long2LongAVLTreeMap();

	public EditDepotScreen(Depot depot, TransportMode mode, ScreenExtension previousScreenExtension) {
		super(depot, TranslationProvider.GUI_MTR_DEPOT_NAME, TranslationProvider.GUI_MTR_DEPOT_COLOR, previousScreenExtension);
		this.mode = mode;
		showScheduleControls = !mode.continuousMovement;
	}

	@Override
	protected void buildForm() {
		final ScrollComponent general = buildNameTab();
		button(general, TranslationProvider.GUI_MTR_EDIT_INSTRUCTIONS.getString(), () -> {
			saveData();
			final ObjectArrayList<DashboardListItem> routes = new ObjectArrayList<>(MinecraftClientData.getFilteredDataSet(mode, MinecraftClientData.getDashboardInstance().routes));
			Collections.sort(routes);
			MinecraftClient.getInstance().openScreen(new Screen(new DashboardListSelectorScreen(new ObjectImmutableList<>(routes), data.getRouteIds(), false, true, this)));
		});
		button(general, TranslationProvider.GUI_MTR_INSTANT_DEPLOY.getString(), () -> {
			saveData();
			InitClient.REGISTRY_CLIENT.sendPacketToServer(new PacketDepotInstantDeploy(operation()));
		});
		button(general, TranslationProvider.GUI_MTR_REFRESH_PATH.getString(), this::generatePath);
		if (showScheduleControls) {
			button(general, TranslationProvider.GUI_MTR_CLEAR_VEHICLES.getString(), () -> {
				saveData();
				InitClient.REGISTRY_CLIENT.sendPacketToServer(new PacketDepotClear(operation()));
			});
			repeat = checkbox(general, TranslationProvider.GUI_MTR_REPEAT_INDEFINITELY.getString(), data.getRepeatInfinitely() && canRepeatIndefinitely(), checked -> {
				if (checked && !canRepeatIndefinitely()) repeat.setChecked(false);
				else generatePath();
			});
		}
		if (mode == TransportMode.AIRPLANE) cruisingAltitude = labeledField(general, TranslationProvider.GUI_MTR_CRUISING_ALTITUDE.getString(), String.valueOf(data.getCruisingAltitude()));
		label(general, TranslationProvider.GUI_MTR_SIDINGS_IN_DEPOT.getString(data.savedRails.size()));
		statusLabel = label(general, "");
		if (!showScheduleControls) return;

		final ScrollComponent schedule = addTab(tr("gui.mtr.depot_schedule"), SCHEDULE_ICON);
		if (mode == TransportMode.TRAIN) {
			PacketTimetable.reset(data.getId());
			PacketTimetable.request(data.getId(), "status");
		}
		modeButton = buttonIn(row(schedule), scheduleMode(), 1F, this::cycleScheduleMode);
		if (mode == TransportMode.TRAIN) {
			timetableEditorControls = group(schedule);
			button(timetableEditorControls, tr("gui.mtr.timetable_open"), () -> {
				saveData();
				TimetableScopeScreen.open(this, data.getRouteIds());
			});
		}
		resetSchedule = group(schedule);
		button(resetSchedule, TranslationProvider.GUI_MTR_RESET_SIGN.getString(), () -> {
			for (UITextInput frequency : frequencies) frequency.setText("0");
			data.getRealTimeDepartures().clear();
			departurePage = 0;
			rebuildDepartures();
			saveData();
		});
		gameTimeSchedule = group(schedule);
		label(gameTimeSchedule, TranslationProvider.GUI_MTR_VEHICLES_PER_HOUR.getString());
		final UIContainer applyAll = row(gameTimeSchedule);
		final UITextInput allFrequency = fieldIn(applyAll, "0", "", 0.5F);
		buttonIn(applyAll, tr("gui.mtr.apply_all_frequencies"), 0.5F, () -> {
			final double value = number(allFrequency, 0, 0, 2.5);
			for (UITextInput input : frequencies) input.setText(String.valueOf(value));
		});
		for (int i = 0; i < HOURS_PER_DAY; i++) {
			final UIContainer row = row(gameTimeSchedule);
			final UIWrappedText hour = new UIWrappedText(getTimeString(i), false);
			hour.setChildOf(row).setWidth(new RelativeConstraint(0.45F)).setY(new CenterConstraint()).setColor(new java.awt.Color(0x404040));
			frequencies[i] = fieldIn(row, String.valueOf(data.getFrequency(i) / 4D), "", 0.55F);
		}
		realTimeSchedule = group(schedule);
		final UIContainer addDeparture = row(realTimeSchedule);
		departureInput = fieldIn(addDeparture, "", "07:10:00 + 10 * 00:03:00", 0.8F);
		buttonIn(addDeparture, "+", 0.2F, () -> {
			if (checkDeparture(departureInput.getText(), true, false)) {
				departureInput.setText("");
				saveData();
			}
		});
		departureSearch = field(realTimeSchedule, "", TranslationProvider.GUI_MTR_SEARCH.getString());
		departureSearch.onUpdate(value -> {
			departurePage = 0;
			rebuildDepartures();
			return Unit.INSTANCE;
		});
		departureRows = group(realTimeSchedule);
		rebuildDepartures();
		updateScheduleMode();
	}

	private UIContainer group(gg.essential.elementa.UIComponent parent) {
		final UIContainer group = new UIContainer();
		group.setChildOf(parent).setWidth(new RelativeConstraint()).setY(new SiblingConstraint(4)).setHeight(new ChildBasedSizeConstraint());
		return group;
	}

	private String scheduleMode() {
		final boolean realTime = timetableMode == null ? data.getUseRealTime() : "real".equals(timetableMode);
		return (realTime ? TranslationProvider.GUI_MTR_SCHEDULE_MODE_REAL_TIME_ON : TranslationProvider.GUI_MTR_SCHEDULE_MODE_REAL_TIME_OFF).getString();
	}

	private void cycleScheduleMode() {
		if (mode != TransportMode.TRAIN) {
			data.setUseRealTime(!data.getUseRealTime());
			updateScheduleMode();
			saveData();
			return;
		}
		if (timetableMode == null || PacketTimetable.pending(data.getId())) return;
		final var player = MinecraftClient.getInstance().getPlayerMapped();
		final boolean canUseTimetable = player != null && player.hasPermissionLevel(2);
		if ("timetable".equals(timetableMode) && !canUseTimetable) return;
		final String nextMode;
		switch (timetableMode) {
			case "game": nextMode = "real"; break;
			case "real": nextMode = canUseTimetable ? "timetable" : "game"; break;
			default: nextMode = "game"; break;
		}
		if (!"timetable".equals(nextMode)) data.setUseRealTime("real".equals(nextMode));
		saveData();
		PacketTimetable.request(data.getId(), nextMode);
		updateScheduleMode();
	}

	private void updateScheduleMode() {
		modeButton.setText("timetable".equals(timetableMode) ? tr("gui.mtr.timetable_mode") : scheduleMode());
		if (timetableEditorControls != null) {
			if ("timetable".equals(timetableMode)) timetableEditorControls.unhide(true);
			else timetableEditorControls.hide(true);
		}
		if ("timetable".equals(timetableMode)) {
			modeButton.setEnabled(!PacketTimetable.pending(data.getId()));
			resetSchedule.hide(true);
			gameTimeSchedule.hide(true);
			realTimeSchedule.hide(true);
			return;
		}
		modeButton.setEnabled(mode != TransportMode.TRAIN || timetableMode != null && !PacketTimetable.pending(data.getId()));
		resetSchedule.unhide(true);
		if (timetableMode == null ? data.getUseRealTime() : "real".equals(timetableMode)) {
			gameTimeSchedule.hide(true);
			realTimeSchedule.unhide(true);
		} else {
			gameTimeSchedule.unhide(true);
			realTimeSchedule.hide(true);
		}
	}

	private void rebuildDepartures() {
		departureRows.clearChildren();
		final ObjectArrayList<String> departures = new ObjectArrayList<>();
		final long offset = System.currentTimeMillis() / MILLIS_PER_DAY * MILLIS_PER_DAY;
		data.getRealTimeDepartures().longStream().mapToObj(departure -> {
			final Calendar calendar = Calendar.getInstance();
			calendar.setTimeInMillis(departure + offset);
			return calendar;
		}).sorted(Comparator.comparingInt(calendar -> calendar.get(Calendar.HOUR_OF_DAY) * 3600 + calendar.get(Calendar.MINUTE) * 60 + calendar.get(Calendar.SECOND))).forEach(calendar -> {
			final String time = String.format("%02d:%02d:%02d", calendar.get(Calendar.HOUR_OF_DAY), calendar.get(Calendar.MINUTE), calendar.get(Calendar.SECOND));
			if (time.contains(departureSearch.getText())) departures.add(time);
		});
		final int pages = Math.max(1, (departures.size() + DEPARTURES_PER_PAGE - 1) / DEPARTURES_PER_PAGE);
		departurePage = Math.max(0, Math.min(departurePage, pages - 1));
		final UIContainer navigation = row(departureRows);
		buttonIn(navigation, "‹", 0.25F, () -> { departurePage--; rebuildDepartures(); });
		final UIWrappedText page = new UIWrappedText((departurePage + 1) + " / " + pages, false);
		page.setChildOf(navigation).setX(new SiblingConstraint()).setY(new CenterConstraint()).setWidth(new RelativeConstraint(0.5F)).setColor(new java.awt.Color(0x404040));
		buttonIn(navigation, "›", 0.25F, () -> { departurePage++; rebuildDepartures(); });
		for (int i = departurePage * DEPARTURES_PER_PAGE; i < Math.min(departures.size(), (departurePage + 1) * DEPARTURES_PER_PAGE); i++) {
			final String time = departures.get(i);
			final UIContainer row = row(departureRows);
			new UIWrappedText(time, false).setChildOf(row).setWidth(new RelativeConstraint(0.8F)).setY(new CenterConstraint()).setColor(new java.awt.Color(0x404040));
			buttonIn(row, "×", 0.2F, () -> {
				checkDeparture(time, false, true);
				saveData();
			});
		}
	}

	@Override
	public void tick2() {
		if (mode == TransportMode.TRAIN && modeButton != null) {
			if (++timetableStatusTicks % 40 == 0) PacketTimetable.request(data.getId(), "status");
			final String latestMode = PacketTimetable.mode(data.getId());
			if (latestMode != null && !PacketTimetable.pending(data.getId()) && (!latestMode.equals(timetableMode)
                    || !"timetable".equals(latestMode) && data.getUseRealTime() != "real".equals(latestMode))) {
				timetableMode = latestMode;
				if (!"timetable".equals(latestMode)) data.setUseRealTime("real".equals(latestMode));
				updateScheduleMode();
			}
			modeButton.setEnabled(timetableMode != null && !PacketTimetable.pending(data.getId()));
		}
		if (statusLabel == null) return;
		final Depot latest = MinecraftClientData.getDashboardInstance().depotIdMap.get(data.getId());
		final String status = "timetable".equals(timetableMode) ? PacketTimetable.deployment(data.getId()) : latest == null ? "" : getSuccessfulSegmentsText(latest).replace('|', '\n');
		if (!status.equals(statusLabel.getText())) statusLabel.setText(status);
	}

	private DepotOperationByIds operation() {
		final DepotOperationByIds operation = new DepotOperationByIds();
		operation.addDepotId(data.getId());
		return operation;
	}

	private void generatePath() {
		if (mode == TransportMode.TRAIN && PacketTimetable.pending(data.getId())) return;
		saveData();
		DEPOT_GENERATION_START_TIME.put(data.getId(), System.currentTimeMillis());
		if (mode == TransportMode.TRAIN) PacketTimetable.request(data.getId(), "refresh");
		else InitClient.REGISTRY_CLIENT.sendPacketToServer(new PacketDepotGenerate(operation()));
	}

	@Override
	protected void saveData() {
		super.saveData();
		if (repeat != null) {
			data.setRepeatInfinitely(canRepeatIndefinitely() && repeat.isChecked());
			for (int i = 0; i < frequencies.length; i++) {
				data.setFrequency(i, (int) Math.round(number(frequencies[i], data.getFrequency(i) / 4D, 0, 2.5) * 4));
			}
		}
		if (cruisingAltitude != null) data.setCruisingAltitude((int) number(cruisingAltitude, data.getCruisingAltitude(), -9999, 99999));
		InitClient.REGISTRY_CLIENT.sendPacketToServer(new PacketUpdateData(new UpdateDataRequest(MinecraftClientData.getDashboardInstance()).addDepot(data)));
	}

	private boolean canRepeatIndefinitely() {
		if (data.routes.isEmpty()) return false;
		final Route firstRoute = MinecraftClientData.getDashboardInstance().routeIdMap.get(Utilities.getElement(data.routes, 0).getId());
		final Route lastRoute = MinecraftClientData.getDashboardInstance().routeIdMap.get(Utilities.getElement(data.routes, -1).getId());
		if (firstRoute == null || lastRoute == null || firstRoute.getRoutePlatforms().isEmpty() || lastRoute.getRoutePlatforms().isEmpty()) return false;
		final Platform firstPlatform = Utilities.getElement(firstRoute.getRoutePlatforms(), 0).getPlatform();
		final Platform lastPlatform = Utilities.getElement(lastRoute.getRoutePlatforms(), -1).getPlatform();
		return firstPlatform != null && lastPlatform != null && firstPlatform.getId() == lastPlatform.getId();
	}

	private boolean checkDeparture(String text, boolean addToList, boolean removeFromList) {
		try {
			final String[] departureSplit = text.replace(" ", "").split("\\+");
			final String[] timeSplit1 = departureSplit[0].split(":");
			final Calendar calendar = Calendar.getInstance();
			calendar.set(Calendar.HOUR_OF_DAY, Integer.parseInt(timeSplit1[0]) % 24);
			calendar.set(Calendar.MINUTE, Integer.parseInt(timeSplit1[1]) % 60);
			calendar.set(Calendar.SECOND, Integer.parseInt(timeSplit1[2]) % 60);
			calendar.set(Calendar.MILLISECOND, 0);
			final int departure = (int) (calendar.getTimeInMillis() % MILLIS_PER_DAY);
			final int multiple;
			final int interval;

			if (departureSplit.length > 1) {
				final String[] intervalSplit = departureSplit[1].split("\\*");
				multiple = Math.min(MILLIS_PER_DAY / MILLIS_PER_SECOND, Integer.parseInt(intervalSplit[0]) + 1);
				final String[] timeSplit2 = intervalSplit[1].split(":");
				interval = (Integer.parseInt(timeSplit2[0]) * 3600 + Integer.parseInt(timeSplit2[1]) * 60 + Integer.parseInt(timeSplit2[2])) * 1000;
			} else {
				multiple = 1;
				interval = 0;
			}

			if (addToList || removeFromList) {
				final LongLinkedOpenHashSet newDepartures = new LongLinkedOpenHashSet();
				for (long i = 0; i < multiple; i++) {
					final long rawDeparture = (departure + i * interval) % MILLIS_PER_DAY;
					newDepartures.add(rawDeparture);
				}
				if (addToList) {
					data.getRealTimeDepartures().addAll(newDepartures);
				} else {
					data.getRealTimeDepartures().removeAll(newDepartures);
				}
				rebuildDepartures();
			}

			return true;
		} catch (Exception ignored) {
		}

		return false;
	}

	private static String getSuccessfulSegmentsText(Depot depot) {
		final long lastGeneratedMillis = depot.getLastGeneratedMillis();
		if (lastGeneratedMillis == 0) {
			return "";
		}

		final long generationStartTime = DEPOT_GENERATION_START_TIME.getOrDefault(depot.getId(), 0);
		if (generationStartTime > lastGeneratedMillis) {
			return TranslationProvider.GUI_MTR_PATH_GENERATING.getString(getTimeDifferenceString(System.currentTimeMillis() - generationStartTime));
		}

		final StringBuilder stringBuilder = new StringBuilder(TranslationProvider.GUI_MTR_PATH_REFRESH_TIME.getString(getTimeDifferenceString(System.currentTimeMillis() - lastGeneratedMillis))).append("|").append(DateFormat.getDateTimeInstance().format(new Date(lastGeneratedMillis))).append("||");

		switch (depot.getLastGeneratedStatus()) {
			case SUCCESSFUL:
				stringBuilder.append(TranslationProvider.GUI_MTR_PATH_FOUND.getString());
				break;
			case NO_SIDINGS:
				stringBuilder.append(TranslationProvider.GUI_MTR_PATH_NOT_GENERATED_NO_SIDINGS.getString());
				break;
			case TWO_PLATFORMS_REQUIRED:
				stringBuilder.append(TranslationProvider.GUI_MTR_PATH_NOT_GENERATED_PLATFORMS.getString());
				break;
		}

		depot.getFailedPlatformIds((lastGeneratedFailedStartId, lastGeneratedFailedEndId) -> stringBuilder.append(TranslationProvider.GUI_MTR_PATH_NOT_FOUND_BETWEEN.getString(
				getRoute(depot, lastGeneratedFailedStartId, lastGeneratedFailedEndId),
				getStation(lastGeneratedFailedStartId),
				getStation(lastGeneratedFailedEndId)
		)), lastGeneratedFailedSidingCount -> stringBuilder.append("|").append(TranslationProvider.GUI_MTR_PATH_NOT_FOUND_SIDINGS.getString(lastGeneratedFailedSidingCount)));

		return stringBuilder.toString();
	}

	private static String getTimeString(int hour) {
		final String hourString = StringUtils.leftPad(String.valueOf(hour), 2, "0");
		return String.format("%s:00-%s:59", hourString, hourString);
	}

	private static String getTimeDifferenceString(long timeDifference) {
		final MutableText mutableText;
		final long newTimeDifference = Math.abs(timeDifference);
		if (newTimeDifference >= HOURS_PER_DAY * 60 * 60 * MILLIS_PER_SECOND) {
			mutableText = TranslationProvider.GUI_MTR_DAYS.getMutableText(newTimeDifference / (HOURS_PER_DAY * 60 * 60 * MILLIS_PER_SECOND));
		} else if (newTimeDifference >= 60 * 60 * MILLIS_PER_SECOND) {
			mutableText = TranslationProvider.GUI_MTR_HOURS.getMutableText(newTimeDifference / (60 * 60 * MILLIS_PER_SECOND));
		} else if (newTimeDifference >= 60 * MILLIS_PER_SECOND) {
			mutableText = TranslationProvider.GUI_MTR_MINUTES.getMutableText(newTimeDifference / (60 * MILLIS_PER_SECOND));
		} else {
			mutableText = TranslationProvider.GUI_MTR_SECONDS.getMutableText(newTimeDifference / MILLIS_PER_SECOND);
		}
		return mutableText.getString();
	}

	private static String getRoute(Depot depot, long lastGeneratedFailedStartId, long lastGeneratedFailedEndId) {
		long previousId = 0;
		String previousRouteName = "";
		for (final Route route : depot.routes) {
			for (final RoutePlatformData routePlatform : route.getRoutePlatforms()) {
				if (routePlatform.platform == null) continue;
				final long thisId = routePlatform.platform.getId();
				if (previousId == lastGeneratedFailedStartId && thisId == lastGeneratedFailedEndId) {
					return IGui.formatStationName(previousRouteName);
				}
				previousId = thisId;
			}
			previousRouteName = route.getName();
		}
		return IGui.formatStationName("");
	}

	private static String getStation(long platformId) {
		final Platform platform = MinecraftClientData.getDashboardInstance().platformIdMap.get(platformId);
		final Station station = platform == null ? null : platform.area;
		return IGui.formatStationName(station == null ? "" : station.getName());
	}
}
