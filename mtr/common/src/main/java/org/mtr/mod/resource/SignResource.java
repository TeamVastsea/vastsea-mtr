package org.mtr.mod.resource;

import net.minecraft.network.chat.Component;
import org.mtr.core.serializer.ReaderBase;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.network.chat.MutableComponent;
import org.mtr.mod.generated.resource.SignResourceSchema;

public final class SignResource extends SignResourceSchema {

	public final boolean hasCustomText;
	// Default signs (the ones bundled with Minecraft Transit Railway) have IDs starting with "!"
	public final boolean isDefault;
	public final String signId;
	private final ResourceLocation parsedTextureId;
	private final int parsedBackgroundColor;

	public SignResource(ReaderBase readerBase) {
		super(readerBase);
		updateData(readerBase);
		this.hasCustomText = !customText.isEmpty();
		this.isDefault = id.startsWith("!");
		this.signId = isDefault ? id.substring(1) : id;
		this.parsedTextureId = CustomResourceTools.formatIdentifierWithDefault(textureResource, "png");
		this.parsedBackgroundColor = CustomResourceTools.colorStringToInt(backgroundColor);
	}

	public ResourceLocation getTexture() {
		return this.parsedTextureId;
	}

	public boolean getFlipTexture() {
		return flipTexture;
	}

	public MutableComponent getCustomText() {
		return Component.translatable(customText);
	}

	public boolean getFlipCustomText() {
		return flipCustomText;
	}

	public boolean getSmall() {
		return small;
	}

	public int getBackgroundColor() {
		return parsedBackgroundColor;
	}
}
