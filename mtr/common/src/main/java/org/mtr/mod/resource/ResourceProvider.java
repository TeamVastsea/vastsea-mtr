package org.mtr.mod.resource;

import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nonnull;
import java.nio.charset.StandardCharsets;

@FunctionalInterface
public interface ResourceProvider {

	@Nonnull
	String get(ResourceLocation identifier);

	default byte[] getBytes(ResourceLocation identifier) {
		return get(identifier).getBytes(StandardCharsets.UTF_8);
	}
}
