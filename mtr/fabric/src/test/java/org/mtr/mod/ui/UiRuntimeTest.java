package org.mtr.mod.ui;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class UiRuntimeTest {
	private static final String ID = "sample:ui/station.mtrui";
	private static final String SOURCE = "<UI params='label: String, clock: Clock'><String>{label} {clock.seconds}</String></UI>";

	@Test
	void differentHostsSharePreparedPagesAndScheduleVisibleInstances(@TempDir Path cache) throws Exception {
		final AtomicInteger reads = new AtomicInteger();
		final UiRuntime.Reload reload = new UiRuntime.Reload(() -> cache, id -> {
			reads.incrementAndGet();
			return SOURCE;
		});
		final AtomicReference<UiRuntime.PreparedPage> first = new AtomicReference<>();
		final AtomicReference<UiRuntime.PreparedPage> second = new AtomicReference<>();
		final AtomicReference<Executor> worker = new AtomicReference<>();
		final AtomicInteger snapshots = new AtomicInteger(), cleared = new AtomicInteger();
		reload.prepare(resources -> {
			try {
				final UiRuntime.PreparedPage prepared = resources.load(ID);
				prepared.page.validateHostInputs(input -> input.equals("label") ? "String" : null);
				worker.set(resources.worker);
				first.set(prepared);
			} catch (Exception e) {
				throw new AssertionError(e);
			}
		});
		reload.prepare(resources -> {
			try {
				second.set(resources.load(ID));
			} catch (Exception e) {
				throw new AssertionError(e);
			}
		});
		reload.finish().get(20, TimeUnit.SECONDS);
		assertEquals(1, reads.get());

		assertNotNull(first.get());
		assertSame(first.get(), second.get());
		// Hosts can decide canvas sizes after loading (for example, from a platform door group's width).
		final UiSurface<Object> other = first.get().createSurface(64, 24, 30, false, Object::new, cleared::incrementAndGet);
		final UiSurface<Object> surface = second.get().createSurface(64, 24, 30, false, Object::new, cleared::incrementAndGet);
		UiRuntime.tick(1000);
		try {
			// Two visible placements of the same logical panel share one snapshot and worker job.
			surface.sample("platform", 40, 1000, (state, inputs) -> {
				snapshots.incrementAndGet();
				inputs.put("label", "Central");
			});
			surface.sample("platform", 40, 1000, (state, inputs) -> fail("Duplicate snapshot"));
			assertEquals(1, snapshots.get());
			assertTrue(surface.hasInstance("platform"));

			// A different host uses the same compiled page and raster cache, with independent instance state.
			other.sample("platform", 40, 1000, (state, inputs) -> inputs.put("label", "Central"));
			final Map<String, Long> before = UiRuntime.statistics();
			UiRuntime.finishFrame(1000);
			CompletableFuture.runAsync(() -> {}, worker.get()).get(10, TimeUnit.SECONDS);
			final Map<String, Long> after = UiRuntime.statistics();
			assertEquals(before.get("rasterizations") + 1, after.get("rasterizations"));
			assertEquals(before.get("rasterCacheHits") + 1, after.get("rasterCacheHits"));
			// The placement leaves view before the job can commit a game texture.
			UiRuntime.tick(2000);
			assertFalse(surface.hasInstance("platform"));
			assertFalse(other.hasInstance("platform"));
			assertEquals(2, cleared.get());

			// A new world can remount the same prepared page without a pack reload.
			surface.sample("platform", 40, 2100, (state, inputs) -> inputs.put("label", "Central"));
			assertTrue(surface.hasInstance("platform"));
			UiRuntime.clearWorld();
			assertFalse(surface.hasInstance("platform"));
			surface.sample("platform", 40, 2200, (state, inputs) -> inputs.put("label", "Central"));
			assertTrue(surface.hasInstance("platform"));
			final long beforeReconnect = UiRuntime.statistics().get("expressionEvaluations");
			UiRuntime.finishFrame(2200);
			CompletableFuture.runAsync(() -> {}, worker.get()).get(10, TimeUnit.SECONDS);
			assertTrue(UiRuntime.statistics().get("expressionEvaluations") > beforeReconnect);
			UiRuntime.clearWorld();

			new UiRuntime.Reload(() -> cache, id -> fail(id)).finish().join();
			assertNull(surface.sample("platform", 40, 2000, (state, inputs) -> fail("Obsolete surface sampled")));
			assertFalse(surface.hasInstance("platform"));
		} finally {
			UiRuntime.clearWorld();
		}
	}

	@Test
	void unavailableFrameReleasesPendingSlotAndAllowsRetry() throws Exception {
		final UiPage page = new UiCompiler(null).load(ID, id -> SOURCE);
		final UiSurface<Object> surface = new UiSurface<>(page, 64, 24, 30, Runnable::run, 0, false, Object::new, () -> {});
		final UiSurface<Object>.Screen screen = surface.new Screen();
		screen.pending = CompletableFuture.completedFuture(null);
		screen.lastInputs = Collections.singletonList("same input as rejected frame");

		assertTrue(screen.releaseUnavailablePendingFrame());
		assertNull(screen.pending);
		assertNull(screen.lastInputs);
	}
}
