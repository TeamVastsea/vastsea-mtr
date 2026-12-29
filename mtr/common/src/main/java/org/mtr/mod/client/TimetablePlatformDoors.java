package org.mtr.mod.client;

import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.mtr.mod.Init;
import org.mtr.mod.block.BlockPSDAPGDoorBase;
import org.mtr.mod.block.PlatformHelper;
import org.mtr.mod.render.PositionAndRotation;

public final class TimetablePlatformDoors {
    private TimetablePlatformDoors() {}

    public static boolean canOpen(AABB doorway, PositionAndRotation position, double doorValue) {
        var world = Minecraft.getInstance().level;
        if (world == null) return false;

        double minX = Double.POSITIVE_INFINITY;
        double minY = Double.POSITIVE_INFINITY;
        double minZ = Double.POSITIVE_INFINITY;
        double maxX = Double.NEGATIVE_INFINITY;
        double maxY = Double.NEGATIVE_INFINITY;
        double maxZ = Double.NEGATIVE_INFINITY;
        for (double x : new double[]{doorway.minX, doorway.maxX}) {
            for (double z : new double[]{doorway.minZ, doorway.maxZ}) {
                var corner = position.transformForwards(new Vec3(x, doorway.maxY, z),
                        Vec3::xRot, Vec3::yRot, Vec3::add);
                minX = Math.min(minX, corner.x);
                minY = Math.min(minY, corner.y);
                minZ = Math.min(minZ, corner.z);
                maxX = Math.max(maxX, corner.x);
                maxY = Math.max(maxY, corner.y);
                maxZ = Math.max(maxZ, corner.z);
            }
        }

        // Use MTR's search radius, visiting every block touched by the expanded doorway bounds.
        boolean canOpen = false;
        for (int x = (int) Math.floor(minX - 1); x <= (int) Math.floor(maxX + 1); x++) {
            for (int y = (int) Math.floor(minY - 2); y <= (int) Math.floor(maxY + 2); y++) {
                for (int z = (int) Math.floor(minZ - 1); z <= (int) Math.floor(maxZ + 1); z++) {
                    var blockPos = Init.newBlockPos(x, y, z);
                    var state = world.getBlockState(blockPos);
                    var block = state.getBlock();
                    if (block instanceof PlatformHelper) {
                        canOpen = true;
                    } else if (block instanceof BlockPSDAPGDoorBase
                            && state.getValue(BlockPSDAPGDoorBase.UNLOCKED)) {
                        canOpen = true;
                        var entity = world.getBlockEntity(blockPos);
                        if (entity != null && entity instanceof BlockPSDAPGDoorBase.BlockEntityBase door) {
                            door.setDoorValue(doorValue);
                        }
                    }
                }
            }
        }
        return canOpen;
    }
}
