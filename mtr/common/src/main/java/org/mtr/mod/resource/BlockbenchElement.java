package org.mtr.mod.resource;

import org.mtr.core.serializer.ReaderBase;
import org.mtr.core.tool.Utilities;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.mtr.mod.render.engine.MtrModelPart;
import org.mtr.mod.generated.resource.BlockbenchElementSchema;
import org.mtr.mod.render.LodModel;
import org.mtr.mod.render.LodTextureSampler;

import javax.annotation.Nullable;
import java.util.List;

public final class BlockbenchElement extends BlockbenchElementSchema {

	public BlockbenchElement(ReaderBase readerBase) {
		super(readerBase);
		updateData(readerBase);
	}

	public String getUuid() {
		return uuid;
	}

	public AABB setModelPart(MtrModelPart parentModelPart, GroupTransformations groupTransformations, ModelDisplayPart modelDisplayPart, float modelYOffset) {
		return setModelPart(parentModelPart, groupTransformations, modelDisplayPart, modelYOffset, null, null, 0, 0);
	}

	public AABB setModelPart(MtrModelPart parentModelPart, GroupTransformations groupTransformations, ModelDisplayPart modelDisplayPart, float modelYOffset, @Nullable List<LodModel.Part> lodBounds, @Nullable LodTextureSampler sampler, int textureWidth, int textureHeight) {
		// Add model Y offset when creating the model parts
		final float originX = -Utilities.getElement(origin, 0, 0D).floatValue();
		final float originY = -Utilities.getElement(origin, 1, 0D).floatValue() - modelYOffset * 16;
		final float originZ = Utilities.getElement(origin, 2, 0D).floatValue();
		final float rotationX = (float) Math.toRadians(-Utilities.getElement(rotation, 0, 0D));
		final float rotationY = (float) Math.toRadians(-Utilities.getElement(rotation, 1, 0D));
		final float rotationZ = (float) Math.toRadians(Utilities.getElement(rotation, 2, 0D));

		final GroupTransformations newGroupTransformations = new GroupTransformations(groupTransformations, origin, rotation);
		final MtrModelPart modelPart = newGroupTransformations.create(parentModelPart, modelYOffset);
		modelPart.setTextureUVOffset(Utilities.getElement(uv_offset, 0, 0L).intValue(), Utilities.getElement(uv_offset, 1, 0L).intValue());

		final float x = -Utilities.getElement(to, 0, 0D).floatValue() - originX;
		final float y = -Utilities.getElement(to, 1, 0D).floatValue() - originY - modelYOffset * 16;
		final float z = Utilities.getElement(from, 2, 0D).floatValue() - originZ;
		final int sizeX = (int) Math.round(Utilities.getElement(to, 0, 0D) - Utilities.getElement(from, 0, 0D));
		final int sizeY = (int) Math.round(Utilities.getElement(to, 1, 0D) - Utilities.getElement(from, 1, 0D));
		final int sizeZ = (int) Math.round(Utilities.getElement(to, 2, 0D) - Utilities.getElement(from, 2, 0D));

		modelPart.addCuboid(x, y, z, sizeX, sizeY, sizeZ, (float) inflate, !shade || mirror_uv);
		if (lodBounds != null) {
			final AABB bounds = newGroupTransformations.getLodBounds(x, y, z, sizeX, sizeY, sizeZ, inflate, modelYOffset);
			lodBounds.add(sampler == null ? new LodModel.Part(bounds, -1) : new LodModel.Part(bounds, sampler.cuboidColors(Utilities.getElement(uv_offset, 0, 0L).intValue(), Utilities.getElement(uv_offset, 1, 0L).intValue(), sizeX, sizeY, sizeZ, textureWidth, textureHeight)));
		}

		newGroupTransformations.create(modelDisplayPart.storedMatrixTransformations, modelYOffset);
		modelDisplayPart.storedMatrixTransformations.add(graphicsHolder -> graphicsHolder.translate(x / 16, y / 16, z / 16));
		modelDisplayPart.width = sizeX;
		modelDisplayPart.height = sizeY;

		final Vec3 vector1 = new Vec3(x, y, z).xRot(rotationX).yRot(rotationY).zRot(rotationZ);
		final Vec3 vector2 = new Vec3(x + sizeX, y + sizeY, z + sizeZ).xRot(rotationX).yRot(rotationY).zRot(rotationZ);

		// Normalize dimensions (16 Blockbench units = 1 Minecraft block)
		return new AABB(
				-(vector1.x + originX) / 16,
				-(vector1.y + originY) / 16,
				-(vector1.z + originZ) / 16,
				-(vector2.x + originX) / 16,
				-(vector2.y + originY) / 16,
				-(vector2.z + originZ) / 16
		);
	}
}
