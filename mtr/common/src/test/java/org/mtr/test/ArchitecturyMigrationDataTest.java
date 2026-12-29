package org.mtr.test;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mtr.mod.block.IBlock;
import org.mtr.mod.data.PersistentStateData;

import java.lang.reflect.Method;

import static org.junit.jupiter.api.Assertions.*;

public class ArchitecturyMigrationDataTest {

	@BeforeAll
	static void initializeMinecraft() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	@Test
	void preservesAnnouncementDataAndDirtyTracking() throws Exception {
		final CompoundTag original = new CompoundTag();
		original.putLongArray("route_ids_with_disabled_announcements", new long[]{1, -3, Long.MAX_VALUE});
		final Method load = PersistentStateData.class.getDeclaredMethod("load", CompoundTag.class);
		load.setAccessible(true);
		final PersistentStateData data = (PersistentStateData) load.invoke(null, original);
		assertTrue(data.getRouteIdHasDisabledAnnouncements(-3));
		assertFalse(data.isDirty());
		data.setRouteIdHasDisabledAnnouncements(1, false);
		data.setRouteIdHasDisabledAnnouncements(5, true);
		assertTrue(data.isDirty());
		final CompoundTag saved = data.save(new CompoundTag());
		assertArrayEquals(new long[]{-3, 5, Long.MAX_VALUE}, saved.getLongArray("route_ids_with_disabled_announcements"));
	}

	@Test
	void nativeStatePropertiesKeepSerializedNames() {
		assertEquals("side", IBlock.SIDE.getName());
		assertEquals("left", IBlock.EnumSide.LEFT.getSerializedName());
		assertEquals("upper", IBlock.DoubleBlockHalf.UPPER.getSerializedName());
		assertEquals(2, IBlock.SIDE.getPossibleValues().size());
	}

	@Test
	void nativePositionPackingRetainsPacketAndNbtEncoding() {
		final BlockPos position = new BlockPos(-100000, -64, 100000);
		assertEquals(position, BlockPos.of(position.asLong()));
	}
}
