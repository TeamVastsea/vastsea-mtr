package org.mtr.compat.mixin;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import org.mtr.compat.VehicleDistanceFog;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(MultiBufferSource.BufferSource.class)
public abstract class VehicleBufferSourceMixin {

	@ModifyVariable(method = "getBuffer", at = @At("HEAD"), argsOnly = true)
	private RenderType mtr$trainDistanceFog(RenderType renderType) {
		return VehicleDistanceFog.wrap(renderType);
	}
}
