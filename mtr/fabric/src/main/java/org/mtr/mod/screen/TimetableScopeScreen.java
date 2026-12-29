package org.mtr.mod.screen;

import org.mtr.core.data.TransportMode;
import org.mtr.libraries.it.unimi.dsi.fastutil.longs.LongArrayList;
import org.mtr.libraries.it.unimi.dsi.fastutil.longs.LongCollection;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.ObjectArrayList;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.ObjectImmutableList;
import org.mtr.mapping.holder.MinecraftClient;
import org.mtr.mapping.holder.Screen;
import org.mtr.mapping.mapper.GraphicsHolder;
import org.mtr.mapping.mapper.ScreenExtension;
import org.mtr.mapping.mapper.TextHelper;
import org.mtr.mod.client.MinecraftClientData;
import org.mtr.mod.packet.PacketTimetable;

import java.util.Collections;

public final class TimetableScopeScreen extends DashboardListSelectorScreen {

    public static void open(ScreenExtension previousScreen, LongCollection initialRoutes) {
        final ObjectArrayList<DashboardListItem> routes = new ObjectArrayList<>(
                MinecraftClientData.getFilteredDataSet(TransportMode.TRAIN, MinecraftClientData.getDashboardInstance().routes));
        routes.removeIf(route -> route.getName(false).isBlank());
        Collections.sort(routes);

        final LongArrayList selected = new LongArrayList();
        for (DashboardListItem route : routes) {
            if (initialRoutes.contains(route.id)) selected.add(route.id);
        }
        MinecraftClient.getInstance().openScreen(new Screen(new TimetableScopeScreen(previousScreen, routes, selected)));
    }

    private TimetableScopeScreen(ScreenExtension previousScreen, ObjectArrayList<DashboardListItem> routes, LongArrayList selected) {
        super(new ObjectImmutableList<>(routes), selected, false, false, previousScreen);
    }

    @Override
    protected void init2() {
        super.init2();
        buttonDone.setMessage(TextHelper.translatable("gui.mtr.timetable_open_selected").data);
    }

    @Override
    protected void updateList() {
        super.updateList();
        buttonDone.active = !selectedIds.isEmpty();
    }

    @Override
    public void renderAdditional(GraphicsHolder graphicsHolder, int mouseX, int mouseY, float delta) {
        super.renderAdditional(graphicsHolder, mouseX, mouseY, delta);
        graphicsHolder.drawCenteredText(TextHelper.translatable("gui.mtr.timetable_scope_title"), width / 2, 4, ARGB_WHITE);
        graphicsHolder.drawCenteredText(TextHelper.translatable(allData.isEmpty() ?
                "gui.mtr.timetable_no_routes" : "gui.mtr.timetable_select_routes"), width / 2, height - SQUARE_SIZE * 3, ARGB_WHITE);
    }

    @Override
    protected void onDone() {
        if (selectedIds.isEmpty()) return;
        PacketTimetable.openRoutes(selectedIds);
        super.onClose2();
    }
}
