package org.mtr.mod.ui;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mtr.libraries.com.google.gson.JsonObject;
import org.mtr.libraries.com.google.gson.JsonParser;

import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class VehicleUiSystemTest {
	private static final String ID = "sample:ui/sign.mtrui";
	private static final String SOURCE = "<UI params=\"car: Car\"><String>{car.index}</String></UI>";

	private static JsonObject manifest(String vehicle) {
		return JsonParser.parseString("{\"vehicleUis\":[{\"vehicleId\":\"" + vehicle + "\",\"ui\":\"" + ID +
				"\",\"texSize\":[64,24],\"slots\":[{\"texArea\":[0,0,64,24],\"pos\":[[[0,1,0],[0,0,0],[1,0,0],[1,1,0]]]}]}]}").getAsJsonObject();
	}

	@Test
	void prepareOnceAndDiscardObsoleteLoads(@TempDir Path cache) throws Exception {
		final VehicleUiSystem.Reload empty = new VehicleUiSystem.Reload(() -> fail("Unexpected cache access"), id -> fail(id));
		empty.collect(new JsonObject());
		assertTrue(empty.finish().isDone());

		final Thread caller = Thread.currentThread();
		final VehicleUiSystem.Reload initial = new VehicleUiSystem.Reload(() -> cache, id -> {
			assertNotSame(caller, Thread.currentThread());
			return SOURCE;
		});
		initial.collect(manifest("a"));
		initial.collect(manifest("b"));
		final JsonObject limitedManifest = manifest("limited");
		final JsonObject limited = limitedManifest.getAsJsonArray("vehicleUis").get(0).getAsJsonObject();
		final JsonObject refresh = new JsonObject();
		refresh.addProperty("maxFps", 10);
		limited.add("refresh", refresh);
		initial.collect(limitedManifest);
		initial.finish().get(20, TimeUnit.SECONDS);
		final UiPage first = VehicleUiSystem.displays("a").get(0).page;
		assertSame(first, VehicleUiSystem.displays("b").get(0).page);
		assertEquals(1000D / 30, VehicleUiSystem.displays("a").get(0).surface.interval, 1E-9);
		assertEquals(100D, VehicleUiSystem.displays("limited").get(0).surface.interval, 1E-9);
		UiRuntime.clearWorld();
		assertSame(first, VehicleUiSystem.displays("a").get(0).page);

		final CountDownLatch started = new CountDownLatch(1);
		final CompletableFuture<String> delayed = new CompletableFuture<>();
		final VehicleUiSystem.Reload stale = new VehicleUiSystem.Reload(() -> cache, id -> {
			started.countDown();
			return delayed.join();
		});
		stale.collect(manifest("stale"));
		final CompletableFuture<Void> pending = stale.finish();
		try {
			assertTrue(started.await(10, TimeUnit.SECONDS));
			new VehicleUiSystem.Reload(() -> cache, id -> SOURCE).finish().join();
		} finally {
			delayed.complete(SOURCE);
		}
		pending.get(10, TimeUnit.SECONDS);
		assertTrue(VehicleUiSystem.displays("stale").isEmpty());

		final VehicleUiSystem.Reload latest = new VehicleUiSystem.Reload(() -> cache, id -> SOURCE);
		latest.collect(manifest("c"));
		latest.finish().get(10, TimeUnit.SECONDS);
		assertSame(first.files.get(ID).programs.get(0), VehicleUiSystem.displays("c").get(0).page.files.get(ID).programs.get(0));
		assertTrue(VehicleUiSystem.displays("a").isEmpty());
	}

}
