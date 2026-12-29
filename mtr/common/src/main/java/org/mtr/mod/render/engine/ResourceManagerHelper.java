package org.mtr.mod.render.engine;

import net.minecraft.DetectedVersion;
import net.minecraft.client.Minecraft;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.Resource;
import org.apache.commons.io.IOUtils;
import net.minecraft.resources.ResourceLocation;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

public final class ResourceManagerHelper {

	public static void readResource(ResourceLocation identifier, Consumer<InputStream> consumer) {
		try {
			final Optional<Resource> optionalResource = Minecraft.getInstance().getResourceManager().getResource(identifier);
			optionalResource.ifPresent(resource -> readResource(resource, consumer));
		} catch (Exception e) {
			RenderEngineLog.error(e);
		}
	}

	public static String readResource(ResourceLocation identifier) {
		final String[] string = {""};
		readResource(identifier, inputStream -> {
			try {
				string[0] = IOUtils.toString(inputStream, StandardCharsets.UTF_8);
			} catch (Exception e) {
				RenderEngineLog.error(e);
			}
		});
		return string[0];
	}

	public static void readAllResources(ResourceLocation identifier, Consumer<InputStream> consumer) {
		try {
			Minecraft.getInstance().getResourceManager().getResourceStack(identifier).forEach(resource -> readResource(resource, consumer));
		} catch (Exception e) {
			RenderEngineLog.error(e);
		}
	}

	public static void readDirectory(String path, BiConsumer<ResourceLocation, InputStream> consumer) {
		try {
			Minecraft.getInstance().getResourceManager()
					.listResourceStacks(path, identifier -> true)
					.forEach((identifier, resources) -> resources.forEach(resource -> readResource(resource, inputStream -> consumer.accept(identifier, inputStream))));
		} catch (Exception e) {
			RenderEngineLog.error(e);
		}
	}

	private static void readResource(Resource resource, Consumer<InputStream> consumer) {
		try (final InputStream inputStream = resource.open()) {
			consumer.accept(inputStream);
		} catch (Exception e) {
			RenderEngineLog.error(e);
		}
	}

	public static int getResourcePackVersion() {
		return DetectedVersion.tryDetectVersion().getPackVersion(PackType.CLIENT_RESOURCES);
	}

	public static int getDataPackVersion() {
		return DetectedVersion.tryDetectVersion().getPackVersion(PackType.SERVER_DATA);
	}
}
