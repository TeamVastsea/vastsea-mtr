package org.mtr.mod;

import org.mtr.core.Generator;
import org.mtr.core.WebserverSetup;

import java.nio.file.Path;

public final class GenerateCommon {

	private GenerateCommon() {
	}

	public static void main(String[] arguments) throws Exception {
		final Path commonDirectory = Path.of(arguments[0]);
		if (arguments[1].equals("website")) {
			Generator.generateTypeScript(commonDirectory, "schema/resource", "../website/src/app/entity/generated");
			return;
		}
		final BuildTools buildTools = new BuildTools(commonDirectory);
		buildTools.downloadTranslations(System.getenv().getOrDefault("MTR_CROWDIN_KEY", ""), System.getenv().getOrDefault("MTR_GEMINI_KEY", ""));
		buildTools.generateTranslations();
		buildTools.copyLootTables("mtr");
		buildTools.copyLootTables("mtrsteamloco");
		buildTools.copyFontDefinition();
		buildTools.copyVehicleTemplates();
		buildTools.getPatreonList(System.getenv().getOrDefault("MTR_PATREON_KEY", ""));
		Generator.generateJava(commonDirectory, "schema/config", "mod/generated/config", false, "mod.config");
		Generator.generateJava(commonDirectory, "schema/resource", "mod/generated/resource", false, "core.data", "mod.resource");
		Generator.generateJava(commonDirectory, "schema/legacy", "legacy/generated/resource", false);
		WebserverSetup.setup(commonDirectory.getParent().toFile(), "common/", "mod");
	}
}
