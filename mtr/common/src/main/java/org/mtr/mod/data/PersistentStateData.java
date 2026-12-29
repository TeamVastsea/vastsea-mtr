package org.mtr.mod.data;

import org.mtr.libraries.it.unimi.dsi.fastutil.longs.LongAVLTreeSet;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
import org.mtr.mod.Init;

import javax.annotation.Nonnull;

/**
 * This class is for storing extra world data that is not stored in Transport Simulation Core.
 * For example, "Disable Next Station Announcements" is a Minecraft-only setting which isn't tracked by Transport Simulation Core.
 */
public final class PersistentStateData extends SavedData {

	private final LongAVLTreeSet routeIdsWithDisabledAnnouncements = new LongAVLTreeSet();

	private static final String KEY_DATA = "route_ids_with_disabled_announcements";

	public static PersistentStateData get(ServerLevel level) {
		return level.getDataStorage().computeIfAbsent(PersistentStateData::load, PersistentStateData::new, Init.MOD_ID);
	}

	private static PersistentStateData load(CompoundTag compoundTag) {
		final PersistentStateData data = new PersistentStateData();
		data.readNbt(compoundTag);
		return data;
	}

	private void readNbt(CompoundTag compoundTag) {
		routeIdsWithDisabledAnnouncements.clear();
		for (final long routeId : compoundTag.getLongArray(KEY_DATA)) {
			routeIdsWithDisabledAnnouncements.add(routeId);
		}
	}

	@Nonnull
	@Override
	public CompoundTag save(CompoundTag compoundTag) {
		compoundTag.putLongArray(KEY_DATA, routeIdsWithDisabledAnnouncements.toLongArray());
		return compoundTag;
	}

	public boolean getRouteIdHasDisabledAnnouncements(long routeId) {
		return routeIdsWithDisabledAnnouncements.contains(routeId);
	}

	public void setRouteIdHasDisabledAnnouncements(long routeId, boolean isDisabled) {
		if (isDisabled) {
			routeIdsWithDisabledAnnouncements.add(routeId);
		} else {
			routeIdsWithDisabledAnnouncements.remove(routeId);
		}
		setDirty();
	}
}
