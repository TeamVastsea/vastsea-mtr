package org.mtr.mod.render.engine;

import org.mtr.mod.Init;

public final class RenderEngineLog {
	private RenderEngineLog() {}

	public static void error(Exception exception) {
		Init.LOGGER.error("MTR rendering error", exception);
	}

	public static void info(String message) {
		Init.LOGGER.info(message);
	}
}
