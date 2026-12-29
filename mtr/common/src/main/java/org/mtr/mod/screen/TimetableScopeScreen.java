package org.mtr.mod.screen;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.client.gui.screens.Screen;
import org.mtr.core.data.TransportMode;
import org.mtr.libraries.it.unimi.dsi.fastutil.longs.LongArrayList;
import org.mtr.libraries.it.unimi.dsi.fastutil.longs.LongCollection;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.ObjectArrayList;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.ObjectImmutableList;
import org.mtr.mod.render.engine.GraphicsContext;
import org.mtr.mod.client.MinecraftClientData;
import org.mtr.mod.packet.PacketTimetable;

import java.util.Collections;

public final class TimetableScopeScreen extends DashboardListSelectorScreen {

    public static void open(Screen previousScreen, LongCollection initialRoutes) {
        final ObjectArrayList<DashboardListItem> routes = new ObjectArrayList<>(
                MinecraftClientData.getFilteredDataSet(TransportMode.TRAIN, MinecraftClientData.getDashboardInstance().routes));
        routes.removeIf(route -> route.getName(false).isBlank());
        Collections.sort(routes);

        final LongArrayList selected = new LongArrayList();
        for (DashboardListItem route : routes) {
            if (initialRoutes.contains(route.id)) selected.add(route.id);
        }
        net.minecraft.client.Minecraft.getInstance().setScreen(new TimetableScopeScreen(previousScreen, routes, selected));
    }

    private TimetableScopeScreen(Screen previousScreen, ObjectArrayList<DashboardListItem> routes, LongArrayList selected) {
        super(new ObjectImmutableList<>(routes), selected, false, false, previousScreen);
    }

    @Override
    protected void init() {
        super.init();
        buttonDone.setMessage(Component.translatable("gui.mtr.timetable_open_selected"));
    }

    @Override
    protected void updateList() {
        super.updateList();
        buttonDone.active = !selectedIds.isEmpty();
    }

    @Override
    public void renderAdditional(GraphicsContext graphicsHolder, int mouseX, int mouseY, float delta) {
        super.renderAdditional(graphicsHolder, mouseX, mouseY, delta);
        graphicsHolder.drawCenteredText(Component.translatable("gui.mtr.timetable_scope_title"), width / 2, 4, ARGB_WHITE);
        graphicsHolder.drawCenteredText(Component.translatable(allData.isEmpty() ?
                "gui.mtr.timetable_no_routes" : "gui.mtr.timetable_select_routes"), width / 2, height - SQUARE_SIZE * 3, ARGB_WHITE);
    }

    @Override
    protected void onDone() {
        if (selectedIds.isEmpty()) return;
        PacketTimetable.openRoutes(selectedIds);
        super.onClose();
    }
}
