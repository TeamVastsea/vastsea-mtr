package org.mtr.mod.resource;

import net.minecraft.network.chat.Component;
import org.mtr.core.serializer.ReaderBase;
import net.minecraft.resources.ResourceLocation;
import org.mtr.mod.generated.resource.LiftResourceSchema;

public final class LiftResource extends LiftResourceSchema {

	public LiftResource(ReaderBase readerBase) {
		super(readerBase);
		updateData(readerBase);
	}

	public String getId() {
		return id;
	}

	public String getName() {
		return Component.translatable(name).getString();
	}

	public int getColor() {
		return CustomResourceTools.colorStringToInt(color);
	}

	public ResourceLocation getTexture() {
		return CustomResourceTools.formatIdentifierWithDefault(textureResource, "png");
	}
}
