package org.mtr.mod.screen;

import gg.essential.elementa.components.ScrollComponent;
import gg.essential.elementa.components.UIWrappedText;
import gg.essential.elementa.components.input.UITextInput;
import kotlin.Unit;
import org.mtr.core.data.Siding;
import org.mtr.core.data.TransportMode;
import org.mtr.core.operation.UpdateDataRequest;
import org.mtr.core.tool.Utilities;
import org.mtr.mapping.holder.MinecraftClient;
import org.mtr.mapping.holder.Screen;
import org.mtr.mapping.mapper.ScreenExtension;
import org.mtr.mod.InitClient;
import org.mtr.mod.client.CustomResourceLoader;
import org.mtr.mod.client.MinecraftClientData;
import org.mtr.mod.data.IGui;
import org.mtr.mod.data.RailType;
import org.mtr.mod.generated.lang.TranslationProvider;
import org.mtr.mod.packet.PacketUpdateData;

import java.util.ArrayList;
import java.util.List;

public class SidingScreen extends ElementaFormScreen {

	private final Siding siding;
	private final TransportMode mode;
	private UITextInput name, maxVehicles, acceleration, deceleration, increaseSpeed, reduceDwell, manualSpeed, timeoutMinutes, timeoutSeconds;
	private CheckControl unlimited, manual, earlyWait;
	private UIWrappedText selectedVehicles;

	public SidingScreen(Siding siding, TransportMode mode, ScreenExtension previousScreenExtension) {
		super(previousScreenExtension);
		this.siding = siding;
		this.mode = mode;
	}

	@Override
	protected void buildForm() {
		final ScrollComponent general = addTab(title(siding.getName()), VEHICLE_ICON);
		name = labeledField(general, TranslationProvider.GUI_MTR_SIDING_NUMBER.getString(), siding.getName());
		name.onUpdate(value -> {
			setTabTitle(0, title(value));
			return Unit.INSTANCE;
		});
		label(general, TranslationProvider.GUI_MTR_SELECTED_VEHICLE.getString());
		selectedVehicles = label(general, "");
		updateSelectedVehicles();
		button(general, tr("selectWorld.edit"), () -> {
			saveData();
			MinecraftClient.getInstance().openScreen(new Screen(new VehicleSelectorScreen(siding, this)));
		});
		if (!mode.continuousMovement) {
			maxVehicles = labeledField(general, TranslationProvider.GUI_MTR_MAX_VEHICLES.getString(), siding.getIsUnlimited() ? "" : String.valueOf(Math.max(1, siding.getMaxVehicles())));
			unlimited = checkbox(general, TranslationProvider.GUI_MTR_UNLIMITED_VEHICLES.getString(), siding.getIsUnlimited(), checked -> {
				if (checked) {
					maxVehicles.setText("");
					manual.setChecked(false);
				} else if (maxVehicles.getText().isEmpty()) maxVehicles.setText("1");
			});
			maxVehicles.onUpdate(value -> {
				unlimited.setChecked(value.isEmpty());
				if (!value.equals("1")) manual.setChecked(false);
				return Unit.INSTANCE;
			});
			acceleration = numberField(general, TranslationProvider.GUI_MTR_ACCELERATION.getString() + " (m/s²)", siding.getAcceleration() * 1000000, 0.1, Siding.MIN_ACCELERATION * 1000000, Siding.MAX_ACCELERATION * 1000000);
			deceleration = numberField(general, TranslationProvider.GUI_MTR_DECELERATION.getString() + " (m/s²)", siding.getDeceleration() * 1000000, 0.1, Siding.MIN_ACCELERATION * 1000000, Siding.MAX_ACCELERATION * 1000000);
			increaseSpeed = numberField(general, TranslationProvider.GUI_MTR_DELAYED_VEHICLE_SPEED_INCREASE_PERCENTAGE.getString() + " (%)", siding.getDelayedVehicleSpeedIncreasePercentage(), 1, 0, 100);
			reduceDwell = numberField(general, TranslationProvider.GUI_MTR_DELAYED_VEHICLE_REDUCE_DWELL_TIME_PERCENTAGE.getString() + " (%)", siding.getDelayedVehicleReduceDwellTimePercentage(), 1, 0, 100);
			earlyWait = checkbox(general, TranslationProvider.GUI_MTR_EARLY_VEHICLE_INCREASE_DWELL_TIME.getString(), siding.getEarlyVehicleIncreaseDwellTime(), checked -> { });

			final ScrollComponent manualPage = addTab(TranslationProvider.GUI_MTR_IS_MANUAL.getString(), MANUAL_ICON);
			manual = checkbox(manualPage, TranslationProvider.GUI_MTR_IS_MANUAL.getString(), siding.getIsManual(), checked -> {
				if (checked) {
					maxVehicles.setText("1");
					unlimited.setChecked(false);
				}
			});
			manualSpeed = numberField(manualPage, TranslationProvider.GUI_MTR_MAX_MANUAL_SPEED.getString() + " (km/h)", siding.getMaxManualSpeed() * 3600, 5, 1, RailType.DIAMOND.speedLimit);
			label(manualPage, TranslationProvider.GUI_MTR_MANUAL_TO_AUTOMATIC_TIME.getString());
			timeoutMinutes = numberField(manualPage, TranslationProvider.GUI_MTR_MINUTES.getString(""), siding.getManualToAutomaticTime() / 60000, 1, 0, 10);
			timeoutSeconds = numberField(manualPage, TranslationProvider.GUI_MTR_SECONDS.getString(""), siding.getManualToAutomaticTime() % 60000 / 1000D, 0.5, 0, 59.5);
		}
	}

	private String title(String value) {
		return (IGui.formatStationName(siding.getDepotName()) + "  " + TranslationProvider.GUI_MTR_SIDING_NUMBER.getString() + " " + value).trim();
	}

	@Override
	public void tick2() {
		updateSelectedVehicles();
	}

	private void updateSelectedVehicles() {
		if (selectedVehicles == null) return;
		final List<String> vehicles = new ArrayList<>();
		siding.getVehicleCars().forEach(car -> {
			final int before = vehicles.size();
			CustomResourceLoader.getVehicleById(mode, car.getVehicleId(), resource -> vehicles.add(resource.left().getName().getString()));
			if (vehicles.size() == before) vehicles.add(car.getVehicleId());
		});
		final String text = String.join("\n", vehicles);
		if (!text.equals(selectedVehicles.getText())) selectedVehicles.setText(text);
	}

	private void saveData() {
		if (name == null) return;
		siding.setName(name.getText());
		if (!mode.continuousMovement) {
			if (manual.isChecked()) siding.setIsManual(true);
			else if (unlimited.isChecked() || maxVehicles.getText().isEmpty()) siding.setUnlimitedVehicles(true);
			else siding.setMaxVehicles((int) number(maxVehicles, 1, 1, 999));
			siding.setAcceleration(Utilities.round(number(acceleration, siding.getAcceleration() * 1000000, Siding.MIN_ACCELERATION * 1000000, Siding.MAX_ACCELERATION * 1000000) / 1000000, 8));
			siding.setDeceleration(Utilities.round(number(deceleration, siding.getDeceleration() * 1000000, Siding.MIN_ACCELERATION * 1000000, Siding.MAX_ACCELERATION * 1000000) / 1000000, 8));
			siding.setDelayedVehicleSpeedIncreasePercentage((int) number(increaseSpeed, siding.getDelayedVehicleSpeedIncreasePercentage(), 0, 100));
			siding.setDelayedVehicleReduceDwellTimePercentage((int) number(reduceDwell, siding.getDelayedVehicleReduceDwellTimePercentage(), 0, 100));
			siding.setEarlyVehicleIncreaseDwellTime(earlyWait.isChecked());
			siding.setMaxManualSpeed(Utilities.kilometersPerHourToMetersPerMillisecond(number(manualSpeed, siding.getMaxManualSpeed() * 3600, 1, RailType.DIAMOND.speedLimit)));
			final double minutes = number(timeoutMinutes, siding.getManualToAutomaticTime() / 60000, 0, 10);
			final double seconds = number(timeoutSeconds, siding.getManualToAutomaticTime() % 60000 / 1000D, 0, 59.5);
			siding.setManualToAutomaticTime((int) (Math.round(Math.min(600, minutes * 60 + seconds) * 2) * 500));
		}
		InitClient.REGISTRY_CLIENT.sendPacketToServer(new PacketUpdateData(new UpdateDataRequest(MinecraftClientData.getDashboardInstance()).addSiding(siding)));
	}

	@Override
	public void onClose2() {
		saveData();
		super.onClose2();
	}
}
