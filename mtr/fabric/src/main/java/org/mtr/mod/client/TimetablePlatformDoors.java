package org.mtr.mod.client;

import org.mtr.mapping.holder.Box;
import org.mtr.mapping.holder.MinecraftClient;
import org.mtr.mapping.holder.Property;
import org.mtr.mapping.holder.Vector3d;
import org.mtr.mod.Init;
import org.mtr.mod.block.BlockPSDAPGDoorBase;
import org.mtr.mod.block.PlatformHelper;
import org.mtr.mod.render.PositionAndRotation;

public final class TimetablePlatformDoors {
    private TimetablePlatformDoors() {}

    public static boolean canOpen(Box doorway, PositionAndRotation position, double doorValue) {
        var world = MinecraftClient.getInstance().getWorldMapped();
        if (world == null) return false;

        double minX = Double.POSITIVE_INFINITY;
        double minY = Double.POSITIVE_INFINITY;
        double minZ = Double.POSITIVE_INFINITY;
        double maxX = Double.NEGATIVE_INFINITY;
        double maxY = Double.NEGATIVE_INFINITY;
        double maxZ = Double.NEGATIVE_INFINITY;
        for (double x : new double[]{doorway.getMinXMapped(), doorway.getMaxXMapped()}) {
            for (double z : new double[]{doorway.getMinZMapped(), doorway.getMaxZMapped()}) {
                var corner = position.transformForwards(new Vector3d(x, doorway.getMaxYMapped(), z),
                        Vector3d::rotateX, Vector3d::rotateY, Vector3d::add);
                minX = Math.min(minX, corner.getXMapped());
                minY = Math.min(minY, corner.getYMapped());
                minZ = Math.min(minZ, corner.getZMapped());
                maxX = Math.max(maxX, corner.getXMapped());
                maxY = Math.max(maxY, corner.getYMapped());
                maxZ = Math.max(maxZ, corner.getZMapped());
            }
        }

        // Use MTR's search radius, visiting every block touched by the expanded doorway bounds.
        boolean canOpen = false;
        for (int x = (int) Math.floor(minX - 1); x <= (int) Math.floor(maxX + 1); x++) {
            for (int y = (int) Math.floor(minY - 2); y <= (int) Math.floor(maxY + 2); y++) {
                for (int z = (int) Math.floor(minZ - 1); z <= (int) Math.floor(maxZ + 1); z++) {
                    var blockPos = Init.newBlockPos(x, y, z);
                    var state = world.getBlockState(blockPos);
                    var block = state.getBlock().data;
                    if (block instanceof PlatformHelper) {
                        canOpen = true;
                    } else if (block instanceof BlockPSDAPGDoorBase
                            && state.get(new Property<>(BlockPSDAPGDoorBase.UNLOCKED.data))) {
                        canOpen = true;
                        var entity = world.getBlockEntity(blockPos);
                        if (entity != null && entity.data instanceof BlockPSDAPGDoorBase.BlockEntityBase door) {
                            door.setDoorValue(doorValue);
                        }
                    }
                }
            }
        }
        return canOpen;
    }
}
