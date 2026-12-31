package org.mtr.mod.block;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;
import static org.mtr.mod.block.IBlock.EnumSide.*;

class PlatformDoorConnectionTest {
	@Test
	void brushPrioritizesMissingReciprocalConnections() {
		assertTrue(SINGLE.needsConnection(null, SINGLE));
		assertTrue(SINGLE.needsConnection(SINGLE, null));
		assertTrue(LEFT.needsConnection(null, SINGLE));
		assertTrue(RIGHT.needsConnection(LEFT, SINGLE));
		assertTrue(MIDDLE.needsConnection(LEFT, SINGLE));
	}

	@Test
	void completedOrIsolatedGlassHasNoConnectionAction() {
		assertFalse(SINGLE.needsConnection(null, null));
		assertFalse(LEFT.needsConnection(null, RIGHT));
		assertFalse(RIGHT.needsConnection(LEFT, null));
		assertFalse(MIDDLE.needsConnection(LEFT, RIGHT));
		assertFalse(MIDDLE.needsConnection(MIDDLE, MIDDLE));
	}

	@Test
	void linkingEdgesKeepsTheOtherSideOfAnExistingGroup() {
		assertEquals(LEFT, fromConnections(false, true));
		assertEquals(RIGHT, fromConnections(true, false));
		assertEquals(MIDDLE, fromConnections(RIGHT.hasLeftConnection(), true));
		assertEquals(MIDDLE, fromConnections(true, LEFT.hasRightConnection()));
		assertEquals(SINGLE, fromConnections(false, false));
	}
}
