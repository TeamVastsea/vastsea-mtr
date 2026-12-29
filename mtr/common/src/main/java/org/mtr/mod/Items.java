package org.mtr.mod;

import net.minecraft.resources.ResourceLocation;

import dev.architectury.registry.registries.RegistrySupplier;

import org.mtr.core.data.TransportMode;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.PlaceOnWaterBlockItem;
import org.mtr.mod.data.RailType;
import org.mtr.mod.item.*;

public final class Items {

	static {
		// Brush and dashboards
		BRUSH = MtrRegistry.registerItem(new ResourceLocation(Init.MOD_ID, "brush"), itemSettings -> new ItemBrush(itemSettings), CreativeModeTabs.CORE);
		RAILWAY_DASHBOARD = MtrRegistry.registerItem(new ResourceLocation(Init.MOD_ID, "dashboard"), itemSettings -> new ItemDashboard(TransportMode.TRAIN, itemSettings), CreativeModeTabs.CORE);
		BOAT_DASHBOARD = MtrRegistry.registerItem(new ResourceLocation(Init.MOD_ID, "dashboard_2"), itemSettings -> new ItemDashboard(TransportMode.BOAT, itemSettings), CreativeModeTabs.CORE);
		CABLE_CAR_DASHBOARD = MtrRegistry.registerItem(new ResourceLocation(Init.MOD_ID, "dashboard_3"), itemSettings -> new ItemDashboard(TransportMode.CABLE_CAR, itemSettings), CreativeModeTabs.CORE);
		AIRPLANE_DASHBOARD = MtrRegistry.registerItem(new ResourceLocation(Init.MOD_ID, "dashboard_4"), itemSettings -> new ItemDashboard(TransportMode.AIRPLANE, itemSettings), CreativeModeTabs.CORE);

		// Misc
		BASIC_DRIVER_KEY = MtrRegistry.registerItem(new ResourceLocation(Init.MOD_ID, "basic_driver_key"), itemSettings -> new ItemDepotDriverKey(itemSettings.stacksTo(1), true, false, false, 0xB6B6B6));
		ADVANCED_DRIVER_KEY = MtrRegistry.registerItem(new ResourceLocation(Init.MOD_ID, "advanced_driver_key"), itemSettings -> new ItemDepotDriverKey(itemSettings.stacksTo(1), true, true, false, 0xFFB6B6));
		GUARD_KEY = MtrRegistry.registerItem(new ResourceLocation(Init.MOD_ID, "guard_key"), itemSettings -> new ItemDepotDriverKey(itemSettings.stacksTo(1), false, true, false, 0xB6FFB6));
		CREATIVE_DRIVER_KEY = MtrRegistry.registerItem(new ResourceLocation(Init.MOD_ID, "creative_driver_key"), itemSettings -> new ItemCreativeDriverKey(itemSettings.stacksTo(1)), CreativeModeTabs.CORE);
		BOAT_NODE = MtrRegistry.registerItem(new ResourceLocation(Init.MOD_ID, "boat_node"), itemSettings -> new PlaceOnWaterBlockItem(Blocks.BOAT_NODE.get(), itemSettings), CreativeModeTabs.CORE);

		// Doors
		APG_DOOR = MtrRegistry.registerItem(new ResourceLocation(Init.MOD_ID, "apg_door"), itemSettings -> new ItemPSDAPGBase(ItemPSDAPGBase.EnumPSDAPGItem.PSD_APG_DOOR, ItemPSDAPGBase.EnumPSDAPGType.APG, itemSettings), CreativeModeTabs.RAILWAY_FACILITIES);
		APG_GLASS = MtrRegistry.registerItem(new ResourceLocation(Init.MOD_ID, "apg_glass"), itemSettings -> new ItemPSDAPGBase(ItemPSDAPGBase.EnumPSDAPGItem.PSD_APG_GLASS, ItemPSDAPGBase.EnumPSDAPGType.APG, itemSettings), CreativeModeTabs.RAILWAY_FACILITIES);
		APG_GLASS_END = MtrRegistry.registerItem(new ResourceLocation(Init.MOD_ID, "apg_glass_end"), itemSettings -> new ItemPSDAPGBase(ItemPSDAPGBase.EnumPSDAPGItem.PSD_APG_GLASS_END, ItemPSDAPGBase.EnumPSDAPGType.APG, itemSettings), CreativeModeTabs.RAILWAY_FACILITIES);
		PSD_DOOR_1 = MtrRegistry.registerItem(new ResourceLocation(Init.MOD_ID, "psd_door"), itemSettings -> new ItemPSDAPGBase(ItemPSDAPGBase.EnumPSDAPGItem.PSD_APG_DOOR, ItemPSDAPGBase.EnumPSDAPGType.PSD_1, itemSettings), CreativeModeTabs.RAILWAY_FACILITIES);
		PSD_GLASS_1 = MtrRegistry.registerItem(new ResourceLocation(Init.MOD_ID, "psd_glass"), itemSettings -> new ItemPSDAPGBase(ItemPSDAPGBase.EnumPSDAPGItem.PSD_APG_GLASS, ItemPSDAPGBase.EnumPSDAPGType.PSD_1, itemSettings), CreativeModeTabs.RAILWAY_FACILITIES);
		PSD_GLASS_END_1 = MtrRegistry.registerItem(new ResourceLocation(Init.MOD_ID, "psd_glass_end"), itemSettings -> new ItemPSDAPGBase(ItemPSDAPGBase.EnumPSDAPGItem.PSD_APG_GLASS_END, ItemPSDAPGBase.EnumPSDAPGType.PSD_1, itemSettings), CreativeModeTabs.RAILWAY_FACILITIES);
		PSD_DOOR_2 = MtrRegistry.registerItem(new ResourceLocation(Init.MOD_ID, "psd_door_2"), itemSettings -> new ItemPSDAPGBase(ItemPSDAPGBase.EnumPSDAPGItem.PSD_APG_DOOR, ItemPSDAPGBase.EnumPSDAPGType.PSD_2, itemSettings), CreativeModeTabs.RAILWAY_FACILITIES);
		PSD_GLASS_2 = MtrRegistry.registerItem(new ResourceLocation(Init.MOD_ID, "psd_glass_2"), itemSettings -> new ItemPSDAPGBase(ItemPSDAPGBase.EnumPSDAPGItem.PSD_APG_GLASS, ItemPSDAPGBase.EnumPSDAPGType.PSD_2, itemSettings), CreativeModeTabs.RAILWAY_FACILITIES);
		PSD_GLASS_END_2 = MtrRegistry.registerItem(new ResourceLocation(Init.MOD_ID, "psd_glass_end_2"), itemSettings -> new ItemPSDAPGBase(ItemPSDAPGBase.EnumPSDAPGItem.PSD_APG_GLASS_END, ItemPSDAPGBase.EnumPSDAPGType.PSD_2, itemSettings), CreativeModeTabs.RAILWAY_FACILITIES);

		// Escalators and lifts
		ESCALATOR = MtrRegistry.registerItem(new ResourceLocation(Init.MOD_ID, "escalator"), itemSettings -> new ItemEscalator(itemSettings), CreativeModeTabs.ESCALATORS_LIFTS);
		LIFT_BUTTONS_LINK_CONNECTOR = MtrRegistry.registerItem(new ResourceLocation(Init.MOD_ID, "lift_buttons_link_connector"), itemSettings -> new ItemLiftButtonsLinkModifier(true, itemSettings), CreativeModeTabs.ESCALATORS_LIFTS);
		LIFT_BUTTONS_LINK_REMOVER = MtrRegistry.registerItem(new ResourceLocation(Init.MOD_ID, "lift_buttons_link_remover"), itemSettings -> new ItemLiftButtonsLinkModifier(false, itemSettings), CreativeModeTabs.ESCALATORS_LIFTS);
		LIFT_DOOR_1 = MtrRegistry.registerItem(new ResourceLocation(Init.MOD_ID, "lift_door_1"), itemSettings -> new ItemPSDAPGBase(ItemPSDAPGBase.EnumPSDAPGItem.PSD_APG_DOOR, ItemPSDAPGBase.EnumPSDAPGType.LIFT_DOOR_1, itemSettings), CreativeModeTabs.ESCALATORS_LIFTS);
		LIFT_DOOR_ODD_1 = MtrRegistry.registerItem(new ResourceLocation(Init.MOD_ID, "lift_door_odd_1"), itemSettings -> new ItemPSDAPGBase(ItemPSDAPGBase.EnumPSDAPGItem.PSD_APG_DOOR, ItemPSDAPGBase.EnumPSDAPGType.LIFT_DOOR_ODD_1, itemSettings), CreativeModeTabs.ESCALATORS_LIFTS);
		LIFT_REFRESHER = MtrRegistry.registerItem(new ResourceLocation(Init.MOD_ID, "lift_refresher"), itemSettings -> new ItemLiftRefresher(itemSettings), CreativeModeTabs.ESCALATORS_LIFTS);

		// Rail connectors and remover
		RAIL_CONNECTOR_20 = MtrRegistry.registerItem(new ResourceLocation(Init.MOD_ID, "rail_connector_20"), itemSettings -> new ItemRailModifier(true, false, true, false, RailType.WOODEN, itemSettings), CreativeModeTabs.CORE);
		RAIL_CONNECTOR_20_ONE_WAY = MtrRegistry.registerItem(new ResourceLocation(Init.MOD_ID, "rail_connector_20_one_way"), itemSettings -> new ItemRailModifier(true, false, true, true, RailType.WOODEN, itemSettings), CreativeModeTabs.CORE);
		RAIL_CONNECTOR_40 = MtrRegistry.registerItem(new ResourceLocation(Init.MOD_ID, "rail_connector_40"), itemSettings -> new ItemRailModifier(true, false, true, false, RailType.STONE, itemSettings), CreativeModeTabs.CORE);
		RAIL_CONNECTOR_40_ONE_WAY = MtrRegistry.registerItem(new ResourceLocation(Init.MOD_ID, "rail_connector_40_one_way"), itemSettings -> new ItemRailModifier(true, false, true, true, RailType.STONE, itemSettings), CreativeModeTabs.CORE);
		RAIL_CONNECTOR_60 = MtrRegistry.registerItem(new ResourceLocation(Init.MOD_ID, "rail_connector_60"), itemSettings -> new ItemRailModifier(true, false, true, false, RailType.EMERALD, itemSettings), CreativeModeTabs.CORE);
		RAIL_CONNECTOR_60_ONE_WAY = MtrRegistry.registerItem(new ResourceLocation(Init.MOD_ID, "rail_connector_60_one_way"), itemSettings -> new ItemRailModifier(true, false, true, true, RailType.EMERALD, itemSettings), CreativeModeTabs.CORE);
		RAIL_CONNECTOR_80 = MtrRegistry.registerItem(new ResourceLocation(Init.MOD_ID, "rail_connector_80"), itemSettings -> new ItemRailModifier(true, false, true, false, RailType.IRON, itemSettings), CreativeModeTabs.CORE);
		RAIL_CONNECTOR_80_ONE_WAY = MtrRegistry.registerItem(new ResourceLocation(Init.MOD_ID, "rail_connector_80_one_way"), itemSettings -> new ItemRailModifier(true, false, true, true, RailType.IRON, itemSettings), CreativeModeTabs.CORE);
		RAIL_CONNECTOR_100 = MtrRegistry.registerItem(new ResourceLocation(Init.MOD_ID, "rail_connector_100"), itemSettings -> new ItemRailModifier(true, false, true, false, RailType.BRICKS, itemSettings), CreativeModeTabs.CORE);
		RAIL_CONNECTOR_100_ONE_WAY = MtrRegistry.registerItem(new ResourceLocation(Init.MOD_ID, "rail_connector_100_one_way"), itemSettings -> new ItemRailModifier(true, false, true, true, RailType.BRICKS, itemSettings), CreativeModeTabs.CORE);
		RAIL_CONNECTOR_120 = MtrRegistry.registerItem(new ResourceLocation(Init.MOD_ID, "rail_connector_120"), itemSettings -> new ItemRailModifier(true, false, true, false, RailType.OBSIDIAN, itemSettings), CreativeModeTabs.CORE);
		RAIL_CONNECTOR_120_ONE_WAY = MtrRegistry.registerItem(new ResourceLocation(Init.MOD_ID, "rail_connector_120_one_way"), itemSettings -> new ItemRailModifier(true, false, true, true, RailType.OBSIDIAN, itemSettings), CreativeModeTabs.CORE);
		RAIL_CONNECTOR_140 = MtrRegistry.registerItem(new ResourceLocation(Init.MOD_ID, "rail_connector_140"), itemSettings -> new ItemRailModifier(true, false, true, false, RailType.PRISMARINE, itemSettings), CreativeModeTabs.CORE);
		RAIL_CONNECTOR_140_ONE_WAY = MtrRegistry.registerItem(new ResourceLocation(Init.MOD_ID, "rail_connector_140_one_way"), itemSettings -> new ItemRailModifier(true, false, true, true, RailType.PRISMARINE, itemSettings), CreativeModeTabs.CORE);
		RAIL_CONNECTOR_160 = MtrRegistry.registerItem(new ResourceLocation(Init.MOD_ID, "rail_connector_160"), itemSettings -> new ItemRailModifier(true, false, true, false, RailType.BLAZE, itemSettings), CreativeModeTabs.CORE);
		RAIL_CONNECTOR_160_ONE_WAY = MtrRegistry.registerItem(new ResourceLocation(Init.MOD_ID, "rail_connector_160_one_way"), itemSettings -> new ItemRailModifier(true, false, true, true, RailType.BLAZE, itemSettings), CreativeModeTabs.CORE);
		RAIL_CONNECTOR_200 = MtrRegistry.registerItem(new ResourceLocation(Init.MOD_ID, "rail_connector_200"), itemSettings -> new ItemRailModifier(true, false, true, false, RailType.QUARTZ, itemSettings), CreativeModeTabs.CORE);
		RAIL_CONNECTOR_200_ONE_WAY = MtrRegistry.registerItem(new ResourceLocation(Init.MOD_ID, "rail_connector_200_one_way"), itemSettings -> new ItemRailModifier(true, false, true, true, RailType.QUARTZ, itemSettings), CreativeModeTabs.CORE);
		RAIL_CONNECTOR_300 = MtrRegistry.registerItem(new ResourceLocation(Init.MOD_ID, "rail_connector_300"), itemSettings -> new ItemRailModifier(true, false, true, false, RailType.DIAMOND, itemSettings), CreativeModeTabs.CORE);
		RAIL_CONNECTOR_300_ONE_WAY = MtrRegistry.registerItem(new ResourceLocation(Init.MOD_ID, "rail_connector_300_one_way"), itemSettings -> new ItemRailModifier(true, false, true, true, RailType.DIAMOND, itemSettings), CreativeModeTabs.CORE);
		RAIL_CONNECTOR_PLATFORM = MtrRegistry.registerItem(new ResourceLocation(Init.MOD_ID, "rail_connector_platform"), itemSettings -> new ItemRailModifier(true, true, true, false, RailType.PLATFORM, itemSettings), CreativeModeTabs.CORE);
		RAIL_CONNECTOR_SIDING = MtrRegistry.registerItem(new ResourceLocation(Init.MOD_ID, "rail_connector_siding"), itemSettings -> new ItemRailModifier(true, true, true, false, RailType.SIDING, itemSettings), CreativeModeTabs.CORE);
		RAIL_CONNECTOR_TURN_BACK = MtrRegistry.registerItem(new ResourceLocation(Init.MOD_ID, "rail_connector_turn_back"), itemSettings -> new ItemRailModifier(true, false, true, false, RailType.TURN_BACK, itemSettings), CreativeModeTabs.CORE);
		RAIL_CONNECTOR_CABLE_CAR = MtrRegistry.registerItem(new ResourceLocation(Init.MOD_ID, "rail_connector_cable_car"), itemSettings -> new ItemRailModifier(false, true, false, true, RailType.CABLE_CAR, itemSettings), CreativeModeTabs.CORE);
		RAIL_CONNECTOR_RUNWAY = MtrRegistry.registerItem(new ResourceLocation(Init.MOD_ID, "rail_connector_runway"), itemSettings -> new ItemRailModifier(false, false, true, true, RailType.RUNWAY, itemSettings), CreativeModeTabs.CORE);
		RAIL_REMOVER = MtrRegistry.registerItem(new ResourceLocation(Init.MOD_ID, "rail_remover"), itemSettings -> new ItemRailModifier(itemSettings), CreativeModeTabs.CORE);

		// Signal connectors
		SIGNAL_CONNECTOR_WHITE = MtrRegistry.registerItem(new ResourceLocation(Init.MOD_ID, "signal_connector_white"), itemSettings -> new ItemSignalModifier(true, ItemSignalModifier.COLORS[0], itemSettings), CreativeModeTabs.CORE);
		SIGNAL_CONNECTOR_ORANGE = MtrRegistry.registerItem(new ResourceLocation(Init.MOD_ID, "signal_connector_orange"), itemSettings -> new ItemSignalModifier(true, ItemSignalModifier.COLORS[1], itemSettings), CreativeModeTabs.CORE);
		SIGNAL_CONNECTOR_MAGENTA = MtrRegistry.registerItem(new ResourceLocation(Init.MOD_ID, "signal_connector_magenta"), itemSettings -> new ItemSignalModifier(true, ItemSignalModifier.COLORS[2], itemSettings), CreativeModeTabs.CORE);
		SIGNAL_CONNECTOR_LIGHT_BLUE = MtrRegistry.registerItem(new ResourceLocation(Init.MOD_ID, "signal_connector_light_blue"), itemSettings -> new ItemSignalModifier(true, ItemSignalModifier.COLORS[3], itemSettings), CreativeModeTabs.CORE);
		SIGNAL_CONNECTOR_YELLOW = MtrRegistry.registerItem(new ResourceLocation(Init.MOD_ID, "signal_connector_yellow"), itemSettings -> new ItemSignalModifier(true, ItemSignalModifier.COLORS[4], itemSettings), CreativeModeTabs.CORE);
		SIGNAL_CONNECTOR_LIME = MtrRegistry.registerItem(new ResourceLocation(Init.MOD_ID, "signal_connector_lime"), itemSettings -> new ItemSignalModifier(true, ItemSignalModifier.COLORS[5], itemSettings), CreativeModeTabs.CORE);
		SIGNAL_CONNECTOR_PINK = MtrRegistry.registerItem(new ResourceLocation(Init.MOD_ID, "signal_connector_pink"), itemSettings -> new ItemSignalModifier(true, ItemSignalModifier.COLORS[6], itemSettings), CreativeModeTabs.CORE);
		SIGNAL_CONNECTOR_GRAY = MtrRegistry.registerItem(new ResourceLocation(Init.MOD_ID, "signal_connector_gray"), itemSettings -> new ItemSignalModifier(true, ItemSignalModifier.COLORS[7], itemSettings), CreativeModeTabs.CORE);
		SIGNAL_CONNECTOR_LIGHT_GRAY = MtrRegistry.registerItem(new ResourceLocation(Init.MOD_ID, "signal_connector_light_gray"), itemSettings -> new ItemSignalModifier(true, ItemSignalModifier.COLORS[8], itemSettings), CreativeModeTabs.CORE);
		SIGNAL_CONNECTOR_CYAN = MtrRegistry.registerItem(new ResourceLocation(Init.MOD_ID, "signal_connector_cyan"), itemSettings -> new ItemSignalModifier(true, ItemSignalModifier.COLORS[9], itemSettings), CreativeModeTabs.CORE);
		SIGNAL_CONNECTOR_PURPLE = MtrRegistry.registerItem(new ResourceLocation(Init.MOD_ID, "signal_connector_purple"), itemSettings -> new ItemSignalModifier(true, ItemSignalModifier.COLORS[10], itemSettings), CreativeModeTabs.CORE);
		SIGNAL_CONNECTOR_BLUE = MtrRegistry.registerItem(new ResourceLocation(Init.MOD_ID, "signal_connector_blue"), itemSettings -> new ItemSignalModifier(true, ItemSignalModifier.COLORS[11], itemSettings), CreativeModeTabs.CORE);
		SIGNAL_CONNECTOR_BROWN = MtrRegistry.registerItem(new ResourceLocation(Init.MOD_ID, "signal_connector_brown"), itemSettings -> new ItemSignalModifier(true, ItemSignalModifier.COLORS[12], itemSettings), CreativeModeTabs.CORE);
		SIGNAL_CONNECTOR_GREEN = MtrRegistry.registerItem(new ResourceLocation(Init.MOD_ID, "signal_connector_green"), itemSettings -> new ItemSignalModifier(true, ItemSignalModifier.COLORS[13], itemSettings), CreativeModeTabs.CORE);
		SIGNAL_CONNECTOR_RED = MtrRegistry.registerItem(new ResourceLocation(Init.MOD_ID, "signal_connector_red"), itemSettings -> new ItemSignalModifier(true, ItemSignalModifier.COLORS[14], itemSettings), CreativeModeTabs.CORE);
		SIGNAL_CONNECTOR_BLACK = MtrRegistry.registerItem(new ResourceLocation(Init.MOD_ID, "signal_connector_black"), itemSettings -> new ItemSignalModifier(true, ItemSignalModifier.COLORS[15], itemSettings), CreativeModeTabs.CORE);

		// Signal removers
		SIGNAL_REMOVER_WHITE = MtrRegistry.registerItem(new ResourceLocation(Init.MOD_ID, "signal_remover_white"), itemSettings -> new ItemSignalModifier(false, ItemSignalModifier.COLORS[0], itemSettings), CreativeModeTabs.CORE);
		SIGNAL_REMOVER_ORANGE = MtrRegistry.registerItem(new ResourceLocation(Init.MOD_ID, "signal_remover_orange"), itemSettings -> new ItemSignalModifier(false, ItemSignalModifier.COLORS[1], itemSettings), CreativeModeTabs.CORE);
		SIGNAL_REMOVER_MAGENTA = MtrRegistry.registerItem(new ResourceLocation(Init.MOD_ID, "signal_remover_magenta"), itemSettings -> new ItemSignalModifier(false, ItemSignalModifier.COLORS[2], itemSettings), CreativeModeTabs.CORE);
		SIGNAL_REMOVER_LIGHT_BLUE = MtrRegistry.registerItem(new ResourceLocation(Init.MOD_ID, "signal_remover_light_blue"), itemSettings -> new ItemSignalModifier(false, ItemSignalModifier.COLORS[3], itemSettings), CreativeModeTabs.CORE);
		SIGNAL_REMOVER_YELLOW = MtrRegistry.registerItem(new ResourceLocation(Init.MOD_ID, "signal_remover_yellow"), itemSettings -> new ItemSignalModifier(false, ItemSignalModifier.COLORS[4], itemSettings), CreativeModeTabs.CORE);
		SIGNAL_REMOVER_LIME = MtrRegistry.registerItem(new ResourceLocation(Init.MOD_ID, "signal_remover_lime"), itemSettings -> new ItemSignalModifier(false, ItemSignalModifier.COLORS[5], itemSettings), CreativeModeTabs.CORE);
		SIGNAL_REMOVER_PINK = MtrRegistry.registerItem(new ResourceLocation(Init.MOD_ID, "signal_remover_pink"), itemSettings -> new ItemSignalModifier(false, ItemSignalModifier.COLORS[6], itemSettings), CreativeModeTabs.CORE);
		SIGNAL_REMOVER_GRAY = MtrRegistry.registerItem(new ResourceLocation(Init.MOD_ID, "signal_remover_gray"), itemSettings -> new ItemSignalModifier(false, ItemSignalModifier.COLORS[7], itemSettings), CreativeModeTabs.CORE);
		SIGNAL_REMOVER_LIGHT_GRAY = MtrRegistry.registerItem(new ResourceLocation(Init.MOD_ID, "signal_remover_light_gray"), itemSettings -> new ItemSignalModifier(false, ItemSignalModifier.COLORS[8], itemSettings), CreativeModeTabs.CORE);
		SIGNAL_REMOVER_CYAN = MtrRegistry.registerItem(new ResourceLocation(Init.MOD_ID, "signal_remover_cyan"), itemSettings -> new ItemSignalModifier(false, ItemSignalModifier.COLORS[9], itemSettings), CreativeModeTabs.CORE);
		SIGNAL_REMOVER_PURPLE = MtrRegistry.registerItem(new ResourceLocation(Init.MOD_ID, "signal_remover_purple"), itemSettings -> new ItemSignalModifier(false, ItemSignalModifier.COLORS[10], itemSettings), CreativeModeTabs.CORE);
		SIGNAL_REMOVER_BLUE = MtrRegistry.registerItem(new ResourceLocation(Init.MOD_ID, "signal_remover_blue"), itemSettings -> new ItemSignalModifier(false, ItemSignalModifier.COLORS[11], itemSettings), CreativeModeTabs.CORE);
		SIGNAL_REMOVER_BROWN = MtrRegistry.registerItem(new ResourceLocation(Init.MOD_ID, "signal_remover_brown"), itemSettings -> new ItemSignalModifier(false, ItemSignalModifier.COLORS[12], itemSettings), CreativeModeTabs.CORE);
		SIGNAL_REMOVER_GREEN = MtrRegistry.registerItem(new ResourceLocation(Init.MOD_ID, "signal_remover_green"), itemSettings -> new ItemSignalModifier(false, ItemSignalModifier.COLORS[13], itemSettings), CreativeModeTabs.CORE);
		SIGNAL_REMOVER_RED = MtrRegistry.registerItem(new ResourceLocation(Init.MOD_ID, "signal_remover_red"), itemSettings -> new ItemSignalModifier(false, ItemSignalModifier.COLORS[14], itemSettings), CreativeModeTabs.CORE);
		SIGNAL_REMOVER_BLACK = MtrRegistry.registerItem(new ResourceLocation(Init.MOD_ID, "signal_remover_black"), itemSettings -> new ItemSignalModifier(false, ItemSignalModifier.COLORS[15], itemSettings), CreativeModeTabs.CORE);

		// Building tools
		BRIDGE_CREATOR_1 = MtrRegistry.registerItem(new ResourceLocation(Init.MOD_ID, "bridge_creator_1"), itemSettings -> new ItemBridgeCreator(1, itemSettings), CreativeModeTabs.CORE);
		BRIDGE_CREATOR_3 = MtrRegistry.registerItem(new ResourceLocation(Init.MOD_ID, "bridge_creator_3"), itemSettings -> new ItemBridgeCreator(3, itemSettings), CreativeModeTabs.CORE);
		BRIDGE_CREATOR_5 = MtrRegistry.registerItem(new ResourceLocation(Init.MOD_ID, "bridge_creator_5"), itemSettings -> new ItemBridgeCreator(5, itemSettings), CreativeModeTabs.CORE);
		BRIDGE_CREATOR_7 = MtrRegistry.registerItem(new ResourceLocation(Init.MOD_ID, "bridge_creator_7"), itemSettings -> new ItemBridgeCreator(7, itemSettings), CreativeModeTabs.CORE);
		BRIDGE_CREATOR_9 = MtrRegistry.registerItem(new ResourceLocation(Init.MOD_ID, "bridge_creator_9"), itemSettings -> new ItemBridgeCreator(9, itemSettings), CreativeModeTabs.CORE);
		TUNNEL_CREATOR_4_3 = MtrRegistry.registerItem(new ResourceLocation(Init.MOD_ID, "tunnel_creator_4_3"), itemSettings -> new ItemTunnelCreator(4, 3, itemSettings), CreativeModeTabs.CORE);
		TUNNEL_CREATOR_4_5 = MtrRegistry.registerItem(new ResourceLocation(Init.MOD_ID, "tunnel_creator_4_5"), itemSettings -> new ItemTunnelCreator(4, 5, itemSettings), CreativeModeTabs.CORE);
		TUNNEL_CREATOR_4_7 = MtrRegistry.registerItem(new ResourceLocation(Init.MOD_ID, "tunnel_creator_4_7"), itemSettings -> new ItemTunnelCreator(4, 7, itemSettings), CreativeModeTabs.CORE);
		TUNNEL_CREATOR_4_9 = MtrRegistry.registerItem(new ResourceLocation(Init.MOD_ID, "tunnel_creator_4_9"), itemSettings -> new ItemTunnelCreator(4, 9, itemSettings), CreativeModeTabs.CORE);
		TUNNEL_CREATOR_5_3 = MtrRegistry.registerItem(new ResourceLocation(Init.MOD_ID, "tunnel_creator_5_3"), itemSettings -> new ItemTunnelCreator(5, 3, itemSettings), CreativeModeTabs.CORE);
		TUNNEL_CREATOR_5_5 = MtrRegistry.registerItem(new ResourceLocation(Init.MOD_ID, "tunnel_creator_5_5"), itemSettings -> new ItemTunnelCreator(5, 5, itemSettings), CreativeModeTabs.CORE);
		TUNNEL_CREATOR_5_7 = MtrRegistry.registerItem(new ResourceLocation(Init.MOD_ID, "tunnel_creator_5_7"), itemSettings -> new ItemTunnelCreator(5, 7, itemSettings), CreativeModeTabs.CORE);
		TUNNEL_CREATOR_5_9 = MtrRegistry.registerItem(new ResourceLocation(Init.MOD_ID, "tunnel_creator_5_9"), itemSettings -> new ItemTunnelCreator(5, 9, itemSettings), CreativeModeTabs.CORE);
		TUNNEL_CREATOR_6_3 = MtrRegistry.registerItem(new ResourceLocation(Init.MOD_ID, "tunnel_creator_6_3"), itemSettings -> new ItemTunnelCreator(6, 3, itemSettings), CreativeModeTabs.CORE);
		TUNNEL_CREATOR_6_5 = MtrRegistry.registerItem(new ResourceLocation(Init.MOD_ID, "tunnel_creator_6_5"), itemSettings -> new ItemTunnelCreator(6, 5, itemSettings), CreativeModeTabs.CORE);
		TUNNEL_CREATOR_6_7 = MtrRegistry.registerItem(new ResourceLocation(Init.MOD_ID, "tunnel_creator_6_7"), itemSettings -> new ItemTunnelCreator(6, 7, itemSettings), CreativeModeTabs.CORE);
		TUNNEL_CREATOR_6_9 = MtrRegistry.registerItem(new ResourceLocation(Init.MOD_ID, "tunnel_creator_6_9"), itemSettings -> new ItemTunnelCreator(6, 9, itemSettings), CreativeModeTabs.CORE);
		TUNNEL_WALL_CREATOR_4_3 = MtrRegistry.registerItem(new ResourceLocation(Init.MOD_ID, "tunnel_wall_creator_4_3"), itemSettings -> new ItemTunnelWallCreator(4, 3, itemSettings), CreativeModeTabs.CORE);
		TUNNEL_WALL_CREATOR_4_5 = MtrRegistry.registerItem(new ResourceLocation(Init.MOD_ID, "tunnel_wall_creator_4_5"), itemSettings -> new ItemTunnelWallCreator(4, 5, itemSettings), CreativeModeTabs.CORE);
		TUNNEL_WALL_CREATOR_4_7 = MtrRegistry.registerItem(new ResourceLocation(Init.MOD_ID, "tunnel_wall_creator_4_7"), itemSettings -> new ItemTunnelWallCreator(4, 7, itemSettings), CreativeModeTabs.CORE);
		TUNNEL_WALL_CREATOR_4_9 = MtrRegistry.registerItem(new ResourceLocation(Init.MOD_ID, "tunnel_wall_creator_4_9"), itemSettings -> new ItemTunnelWallCreator(4, 9, itemSettings), CreativeModeTabs.CORE);
		TUNNEL_WALL_CREATOR_5_3 = MtrRegistry.registerItem(new ResourceLocation(Init.MOD_ID, "tunnel_wall_creator_5_3"), itemSettings -> new ItemTunnelWallCreator(5, 3, itemSettings), CreativeModeTabs.CORE);
		TUNNEL_WALL_CREATOR_5_5 = MtrRegistry.registerItem(new ResourceLocation(Init.MOD_ID, "tunnel_wall_creator_5_5"), itemSettings -> new ItemTunnelWallCreator(5, 5, itemSettings), CreativeModeTabs.CORE);
		TUNNEL_WALL_CREATOR_5_7 = MtrRegistry.registerItem(new ResourceLocation(Init.MOD_ID, "tunnel_wall_creator_5_7"), itemSettings -> new ItemTunnelWallCreator(5, 7, itemSettings), CreativeModeTabs.CORE);
		TUNNEL_WALL_CREATOR_5_9 = MtrRegistry.registerItem(new ResourceLocation(Init.MOD_ID, "tunnel_wall_creator_5_9"), itemSettings -> new ItemTunnelWallCreator(5, 9, itemSettings), CreativeModeTabs.CORE);
		TUNNEL_WALL_CREATOR_6_3 = MtrRegistry.registerItem(new ResourceLocation(Init.MOD_ID, "tunnel_wall_creator_6_3"), itemSettings -> new ItemTunnelWallCreator(6, 3, itemSettings), CreativeModeTabs.CORE);
		TUNNEL_WALL_CREATOR_6_5 = MtrRegistry.registerItem(new ResourceLocation(Init.MOD_ID, "tunnel_wall_creator_6_5"), itemSettings -> new ItemTunnelWallCreator(6, 5, itemSettings), CreativeModeTabs.CORE);
		TUNNEL_WALL_CREATOR_6_7 = MtrRegistry.registerItem(new ResourceLocation(Init.MOD_ID, "tunnel_wall_creator_6_7"), itemSettings -> new ItemTunnelWallCreator(6, 7, itemSettings), CreativeModeTabs.CORE);
		TUNNEL_WALL_CREATOR_6_9 = MtrRegistry.registerItem(new ResourceLocation(Init.MOD_ID, "tunnel_wall_creator_6_9"), itemSettings -> new ItemTunnelWallCreator(6, 9, itemSettings), CreativeModeTabs.CORE);
	}

	public static final RegistrySupplier<Item> BRUSH;
	public static final RegistrySupplier<Item> AIRPLANE_DASHBOARD;
	public static final RegistrySupplier<Item> APG_DOOR;
	public static final RegistrySupplier<Item> APG_GLASS;
	public static final RegistrySupplier<Item> APG_GLASS_END;
	public static final RegistrySupplier<Item> BOAT_DASHBOARD;
	public static final RegistrySupplier<Item> BOAT_NODE;
	public static final RegistrySupplier<Item> BRIDGE_CREATOR_1;
	public static final RegistrySupplier<Item> BRIDGE_CREATOR_3;
	public static final RegistrySupplier<Item> BRIDGE_CREATOR_5;
	public static final RegistrySupplier<Item> BRIDGE_CREATOR_7;
	public static final RegistrySupplier<Item> BRIDGE_CREATOR_9;
	public static final RegistrySupplier<Item> CABLE_CAR_DASHBOARD;
	public static final RegistrySupplier<Item> GUARD_KEY;
	public static final RegistrySupplier<Item> BASIC_DRIVER_KEY;
	public static final RegistrySupplier<Item> ADVANCED_DRIVER_KEY;
	public static final RegistrySupplier<Item> CREATIVE_DRIVER_KEY;
	public static final RegistrySupplier<Item> ESCALATOR;
	public static final RegistrySupplier<Item> LIFT_BUTTONS_LINK_CONNECTOR;
	public static final RegistrySupplier<Item> LIFT_BUTTONS_LINK_REMOVER;
	public static final RegistrySupplier<Item> LIFT_DOOR_1;
	public static final RegistrySupplier<Item> LIFT_DOOR_ODD_1;
	public static final RegistrySupplier<Item> LIFT_REFRESHER;
	public static final RegistrySupplier<Item> PSD_DOOR_1;
	public static final RegistrySupplier<Item> PSD_DOOR_2;
	public static final RegistrySupplier<Item> PSD_GLASS_1;
	public static final RegistrySupplier<Item> PSD_GLASS_2;
	public static final RegistrySupplier<Item> PSD_GLASS_END_1;
	public static final RegistrySupplier<Item> PSD_GLASS_END_2;
	public static final RegistrySupplier<Item> RAIL_CONNECTOR_100;
	public static final RegistrySupplier<Item> RAIL_CONNECTOR_100_ONE_WAY;
	public static final RegistrySupplier<Item> RAIL_CONNECTOR_120;
	public static final RegistrySupplier<Item> RAIL_CONNECTOR_120_ONE_WAY;
	public static final RegistrySupplier<Item> RAIL_CONNECTOR_140;
	public static final RegistrySupplier<Item> RAIL_CONNECTOR_140_ONE_WAY;
	public static final RegistrySupplier<Item> RAIL_CONNECTOR_160;
	public static final RegistrySupplier<Item> RAIL_CONNECTOR_160_ONE_WAY;
	public static final RegistrySupplier<Item> RAIL_CONNECTOR_20;
	public static final RegistrySupplier<Item> RAIL_CONNECTOR_20_ONE_WAY;
	public static final RegistrySupplier<Item> RAIL_CONNECTOR_200;
	public static final RegistrySupplier<Item> RAIL_CONNECTOR_200_ONE_WAY;
	public static final RegistrySupplier<Item> RAIL_CONNECTOR_300;
	public static final RegistrySupplier<Item> RAIL_CONNECTOR_300_ONE_WAY;
	public static final RegistrySupplier<Item> RAIL_CONNECTOR_40;
	public static final RegistrySupplier<Item> RAIL_CONNECTOR_40_ONE_WAY;
	public static final RegistrySupplier<Item> RAIL_CONNECTOR_60;
	public static final RegistrySupplier<Item> RAIL_CONNECTOR_60_ONE_WAY;
	public static final RegistrySupplier<Item> RAIL_CONNECTOR_80;
	public static final RegistrySupplier<Item> RAIL_CONNECTOR_80_ONE_WAY;
	public static final RegistrySupplier<Item> RAIL_CONNECTOR_CABLE_CAR;
	public static final RegistrySupplier<Item> RAIL_CONNECTOR_PLATFORM;
	public static final RegistrySupplier<Item> RAIL_CONNECTOR_RUNWAY;
	public static final RegistrySupplier<Item> RAIL_CONNECTOR_SIDING;
	public static final RegistrySupplier<Item> RAIL_CONNECTOR_TURN_BACK;
	public static final RegistrySupplier<Item> RAIL_REMOVER;
	public static final RegistrySupplier<Item> RAILWAY_DASHBOARD;
	public static final RegistrySupplier<Item> SIGNAL_CONNECTOR_BLACK;
	public static final RegistrySupplier<Item> SIGNAL_CONNECTOR_BLUE;
	public static final RegistrySupplier<Item> SIGNAL_CONNECTOR_BROWN;
	public static final RegistrySupplier<Item> SIGNAL_CONNECTOR_CYAN;
	public static final RegistrySupplier<Item> SIGNAL_CONNECTOR_GRAY;
	public static final RegistrySupplier<Item> SIGNAL_CONNECTOR_GREEN;
	public static final RegistrySupplier<Item> SIGNAL_CONNECTOR_LIGHT_BLUE;
	public static final RegistrySupplier<Item> SIGNAL_CONNECTOR_LIGHT_GRAY;
	public static final RegistrySupplier<Item> SIGNAL_CONNECTOR_LIME;
	public static final RegistrySupplier<Item> SIGNAL_CONNECTOR_MAGENTA;
	public static final RegistrySupplier<Item> SIGNAL_CONNECTOR_ORANGE;
	public static final RegistrySupplier<Item> SIGNAL_CONNECTOR_PINK;
	public static final RegistrySupplier<Item> SIGNAL_CONNECTOR_PURPLE;
	public static final RegistrySupplier<Item> SIGNAL_CONNECTOR_RED;
	public static final RegistrySupplier<Item> SIGNAL_CONNECTOR_WHITE;
	public static final RegistrySupplier<Item> SIGNAL_CONNECTOR_YELLOW;
	public static final RegistrySupplier<Item> SIGNAL_REMOVER_BLACK;
	public static final RegistrySupplier<Item> SIGNAL_REMOVER_BLUE;
	public static final RegistrySupplier<Item> SIGNAL_REMOVER_BROWN;
	public static final RegistrySupplier<Item> SIGNAL_REMOVER_CYAN;
	public static final RegistrySupplier<Item> SIGNAL_REMOVER_GRAY;
	public static final RegistrySupplier<Item> SIGNAL_REMOVER_GREEN;
	public static final RegistrySupplier<Item> SIGNAL_REMOVER_LIGHT_BLUE;
	public static final RegistrySupplier<Item> SIGNAL_REMOVER_LIGHT_GRAY;
	public static final RegistrySupplier<Item> SIGNAL_REMOVER_LIME;
	public static final RegistrySupplier<Item> SIGNAL_REMOVER_MAGENTA;
	public static final RegistrySupplier<Item> SIGNAL_REMOVER_ORANGE;
	public static final RegistrySupplier<Item> SIGNAL_REMOVER_PINK;
	public static final RegistrySupplier<Item> SIGNAL_REMOVER_PURPLE;
	public static final RegistrySupplier<Item> SIGNAL_REMOVER_RED;
	public static final RegistrySupplier<Item> SIGNAL_REMOVER_WHITE;
	public static final RegistrySupplier<Item> SIGNAL_REMOVER_YELLOW;
	public static final RegistrySupplier<Item> TUNNEL_CREATOR_4_3;
	public static final RegistrySupplier<Item> TUNNEL_CREATOR_4_5;
	public static final RegistrySupplier<Item> TUNNEL_CREATOR_4_7;
	public static final RegistrySupplier<Item> TUNNEL_CREATOR_4_9;
	public static final RegistrySupplier<Item> TUNNEL_CREATOR_5_3;
	public static final RegistrySupplier<Item> TUNNEL_CREATOR_5_5;
	public static final RegistrySupplier<Item> TUNNEL_CREATOR_5_7;
	public static final RegistrySupplier<Item> TUNNEL_CREATOR_5_9;
	public static final RegistrySupplier<Item> TUNNEL_CREATOR_6_3;
	public static final RegistrySupplier<Item> TUNNEL_CREATOR_6_5;
	public static final RegistrySupplier<Item> TUNNEL_CREATOR_6_7;
	public static final RegistrySupplier<Item> TUNNEL_CREATOR_6_9;
	public static final RegistrySupplier<Item> TUNNEL_WALL_CREATOR_4_3;
	public static final RegistrySupplier<Item> TUNNEL_WALL_CREATOR_4_5;
	public static final RegistrySupplier<Item> TUNNEL_WALL_CREATOR_4_7;
	public static final RegistrySupplier<Item> TUNNEL_WALL_CREATOR_4_9;
	public static final RegistrySupplier<Item> TUNNEL_WALL_CREATOR_5_3;
	public static final RegistrySupplier<Item> TUNNEL_WALL_CREATOR_5_5;
	public static final RegistrySupplier<Item> TUNNEL_WALL_CREATOR_5_7;
	public static final RegistrySupplier<Item> TUNNEL_WALL_CREATOR_5_9;
	public static final RegistrySupplier<Item> TUNNEL_WALL_CREATOR_6_3;
	public static final RegistrySupplier<Item> TUNNEL_WALL_CREATOR_6_5;
	public static final RegistrySupplier<Item> TUNNEL_WALL_CREATOR_6_7;
	public static final RegistrySupplier<Item> TUNNEL_WALL_CREATOR_6_9;

	public static void init() {
		Init.LOGGER.info("Registering Minecraft Transit Railway items");
	}
}
