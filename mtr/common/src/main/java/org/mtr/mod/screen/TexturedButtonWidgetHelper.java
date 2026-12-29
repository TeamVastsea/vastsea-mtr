package org.mtr.mod.screen;

import net.minecraft.client.gui.components.Button;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.network.chat.MutableComponent;

/**
 * This is a helper class to create {@link MtrTexturedButton} elements.
 * If no disabled button texture is provided, the normal texture will be used (although it's not good practice to not have a disabled texture).
 */
public interface TexturedButtonWidgetHelper {

	static MtrTexturedButton create(int x, int y, int width, int height, ResourceLocation normalTexture, ResourceLocation highlightedTexture, ResourceLocation disabledTexture, Button.OnPress onPress) {
		return new MtrTexturedButton(x, y, width, height, normalTexture, highlightedTexture, disabledTexture, onPress);
	}

	static MtrTexturedButton create(int x, int y, int width, int height, ResourceLocation normalTexture, ResourceLocation highlightedTexture, ResourceLocation disabledTexture, Button.OnPress onPress, String message) {
		return new MtrTexturedButton(x, y, width, height, normalTexture, highlightedTexture, disabledTexture, onPress, message);
	}

	static MtrTexturedButton create(int x, int y, int width, int height, ResourceLocation normalTexture, ResourceLocation highlightedTexture, ResourceLocation disabledTexture, Button.OnPress onPress, MutableComponent message) {
		return new MtrTexturedButton(x, y, width, height, normalTexture, highlightedTexture, disabledTexture, onPress, message);
	}

	static MtrTexturedButton create(int x, int y, int width, int height, ResourceLocation normalTexture, ResourceLocation highlightedTexture, Button.OnPress onPress) {
		return new MtrTexturedButton(x, y, width, height, normalTexture, highlightedTexture, normalTexture, onPress);
	}

	static MtrTexturedButton create(int x, int y, int width, int height, ResourceLocation normalTexture, ResourceLocation highlightedTexture, Button.OnPress onPress, String message) {
		return new MtrTexturedButton(x, y, width, height, normalTexture, highlightedTexture, normalTexture, onPress, message);
	}

	static MtrTexturedButton create(int x, int y, int width, int height, ResourceLocation normalTexture, ResourceLocation highlightedTexture, Button.OnPress onPress, MutableComponent message) {
		return new MtrTexturedButton(x, y, width, height, normalTexture, highlightedTexture, normalTexture, onPress, message);
	}
}
