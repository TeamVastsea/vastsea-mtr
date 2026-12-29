package org.mtr.mod;

import net.minecraft.world.level.Level;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;

import net.minecraft.server.level.ServerLevel;

import net.minecraft.server.MinecraftServer;

import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import dev.architectury.event.events.common.CommandRegistrationEvent;
import dev.architectury.event.events.common.LifecycleEvent;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import dev.architectury.event.events.common.PlayerEvent;
import dev.architectury.event.events.common.TickEvent;
import org.apache.commons.io.FileUtils;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.mtr.core.Main;
import org.mtr.core.data.Position;
import org.mtr.core.operation.DepotOperationByName;
import org.mtr.core.operation.SetTime;
import org.mtr.core.serializer.SerializedDataBase;
import org.mtr.core.servlet.OperationProcessor;
import org.mtr.core.servlet.QueueObject;
import org.mtr.core.servlet.Webserver;
import org.mtr.core.tool.Utilities;
import org.mtr.libraries.com.google.gson.JsonElement;
import org.mtr.libraries.com.google.gson.JsonParser;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.Object2ObjectAVLTreeMap;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.Object2ObjectArrayMap;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.ObjectArrayList;
import org.mtr.mixin.PlayerTeleportationStateAccessor;
import org.mtr.mod.config.Config;
import org.mtr.mod.data.ArrivalsCacheServer;
import org.mtr.mod.data.RailActionModule;
import org.mtr.mod.generated.lang.TranslationProvider;
import org.mtr.mod.packet.*;
import org.mtr.mod.servlet.MinecraftOperationProcessor;
import org.mtr.mod.servlet.RequestHelper;

import javax.annotation.Nullable;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.management.ManagementFactory;
import java.net.HttpURLConnection;
import java.net.ServerSocket;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Random;
import java.util.UUID;
import java.util.function.Consumer;

public final class Init implements Utilities {

	private static Main main;
	private static int serverPort;
	private static Runnable sendWorldTimeUpdate;
	private static boolean canSendWorldTimeUpdate = true;
	private static boolean isDedicatedServer = true;
	private static int serverTick;
	private static long lastSavedMillis;
	private static Consumer<Webserver> webserverSetup;

	public static final String MOD_ID = "mtr";
	public static final String MOD_ID_NTE = "mtrsteamloco";
	public static final Logger LOGGER = LogManager.getLogger("MinecraftTransitRailway");
	public static final int SECONDS_PER_MC_HOUR = 50;
	public static final int AUTOSAVE_INTERVAL = 30000;
	public static final RequestHelper REQUEST_HELPER = new RequestHelper();

	private static final int MILLIS_PER_MC_DAY = SECONDS_PER_MC_HOUR * MILLIS_PER_SECOND * HOURS_PER_DAY;
	private static final Object2ObjectArrayMap<ServerLevel, RailActionModule> RAIL_ACTION_MODULES = new Object2ObjectArrayMap<>();
	private static final ObjectArrayList<String> WORLD_ID_LIST = new ObjectArrayList<>();
	private static final Object2ObjectAVLTreeMap<UUID, Runnable> RIDING_PLAYERS = new Object2ObjectAVLTreeMap<>();

	public static void init() {
		LOGGER.info("Starting Minecraft with arguments:\n{}", String.join("\n", ManagementFactory.getRuntimeMXBean().getInputArguments()));
		AsciiArt.print();
		Blocks.init();
		Items.init();
		BlockEntityTypes.init();
		EntityTypes.init();
		CreativeModeTabs.init();
		SoundEvents.init();

		// Register packets
		PacketNetwork.init();
		PacketNetwork.registerPacket(PacketAddBalance.class, PacketAddBalance::new);
		PacketNetwork.registerPacket(PacketBlockRails.class, PacketBlockRails::new);
		PacketNetwork.registerPacket(PacketBroadcastRailActions.class, PacketBroadcastRailActions::new);
		PacketNetwork.registerPacket(PacketCheckRouteIdHasDisabledAnnouncements.class, PacketCheckRouteIdHasDisabledAnnouncements::new);
		PacketNetwork.registerPacket(PacketDeleteData.class, PacketDeleteData::new);
		PacketNetwork.registerPacket(PacketDeleteRailAction.class, PacketDeleteRailAction::new);
		PacketNetwork.registerPacket(PacketDepotClear.class, PacketDepotClear::new);
		PacketNetwork.registerPacket(PacketDepotInstantDeploy.class, PacketDepotInstantDeploy::new);
		PacketNetwork.registerPacket(PacketTimetable.class, PacketTimetable::new);
		PacketNetwork.registerPacket(PacketDepotGenerate.class, PacketDepotGenerate::new);
		PacketNetwork.registerPacket(PacketDriveTrain.class, PacketDriveTrain::new);
		PacketNetwork.registerPacket(PacketFetchArrivals.class, PacketFetchArrivals::new);
		PacketNetwork.registerPacket(PacketForwardClientRequest.class, PacketForwardClientRequest::new);
		PacketNetwork.registerPacket(PacketUpdateKeyDispenserConfig.class, PacketUpdateKeyDispenserConfig::new);
		PacketNetwork.registerPacket(PacketOpenBlockEntityScreen.class, PacketOpenBlockEntityScreen::new);
		PacketNetwork.registerPacket(PacketOpenDashboardScreen.class, PacketOpenDashboardScreen::new);
		PacketNetwork.registerPacket(PacketOpenLiftCustomizationScreen.class, PacketOpenLiftCustomizationScreen::new);
		PacketNetwork.registerPacket(PacketOpenPIDSConfigScreen.class, PacketOpenPIDSConfigScreen::new);
		PacketNetwork.registerPacket(PacketOpenTicketMachineScreen.class, PacketOpenTicketMachineScreen::new);
		PacketNetwork.registerPacket(PacketPressLiftButton.class, PacketPressLiftButton::new);
		PacketNetwork.registerPacket(PacketRequestData.class, PacketRequestData::new);
		PacketNetwork.registerPacket(PacketSetRouteIdHasDisabledAnnouncements.class, PacketSetRouteIdHasDisabledAnnouncements::new);
		PacketNetwork.registerPacket(PacketTurnOnBlockEntity.class, PacketTurnOnBlockEntity::new);
		PacketNetwork.registerPacket(PacketUpdateData.class, PacketUpdateData::new);
		PacketNetwork.registerPacket(PacketUpdateEyeCandyConfig.class, PacketUpdateEyeCandyConfig::new);
		PacketNetwork.registerPacket(PacketUpdateLastRailStyles.class, PacketUpdateLastRailStyles::new);
		PacketNetwork.registerPacket(PacketUpdateLiftTrackFloorConfig.class, PacketUpdateLiftTrackFloorConfig::new);
		PacketNetwork.registerPacket(PacketUpdatePIDSConfig.class, PacketUpdatePIDSConfig::new);
		PacketNetwork.registerPacket(PacketUpdateRailwaySignConfig.class, PacketUpdateRailwaySignConfig::new);
		PacketNetwork.registerPacket(PacketUpdateSignalConfig.class, PacketUpdateSignalConfig::new);
		PacketNetwork.registerPacket(PacketUpdateTrainAnnouncerConfig.class, PacketUpdateTrainAnnouncerConfig::new);
		PacketNetwork.registerPacket(PacketUpdateTrainScheduleSensorConfig.class, PacketUpdateTrainScheduleSensorConfig::new);
		PacketNetwork.registerPacket(PacketUpdateTrainSensorConfig.class, PacketUpdateTrainSensorConfig::new);
		PacketNetwork.registerPacket(PacketUpdateVehiclesLifts.class, PacketUpdateVehiclesLifts::new);
		PacketNetwork.registerPacket(PacketUpdateVehicleRidingEntities.class, PacketUpdateVehicleRidingEntities::new);

		// Register command
		CommandRegistrationEvent.EVENT.register((dispatcher, registryAccess, selection) -> {
			final var command = dispatcher.register(Commands.literal("mtr")
					.then(Commands.literal("timetable")
							.requires(source -> source.hasPermission(2))
							.executes(context -> {
								final ServerPlayer player = context.getSource().getPlayer();
								if (player == null) {
									context.getSource().sendFailure(Component.literal("请在游戏中打开时刻表编辑器。"));
									return 0;
								}
								PacketTimetable.open(player, 0);
								return 1;
							}))
					.then(depotOperationCommand("generatePath", DepotOperation.GENERATE))
					.then(depotOperationCommand("clearVehicles", DepotOperation.CLEAR))
					.then(depotOperationCommand("instantDeploy", DepotOperation.INSTANT_DEPLOY))
					.then(Commands.literal("restoreWorld")
							.requires(source -> source.hasPermission(4))
							.then(Commands.argument("worldDirectory", StringArgumentType.string())
									.then(Commands.argument("backupDirectory", StringArgumentType.string())
											.executes(Init::restoreWorldFromCommand)))));
			dispatcher.register(Commands.literal("minecrafttransitrailway").redirect(command));
		});

		// Register events
		LifecycleEvent.SERVER_STARTED.register(server -> {
			final MinecraftServer minecraftServer = server;
			// Start up the backend
			RAIL_ACTION_MODULES.clear();
			WORLD_ID_LIST.clear();
			minecraftServer.getAllLevels().forEach(level -> {
				final ServerLevel serverWorld = level;
				RAIL_ACTION_MODULES.put(serverWorld, new RailActionModule(serverWorld));
				WORLD_ID_LIST.add(getWorldId(serverWorld));
			});

			Config.init(minecraftServer.getServerDirectory());
			final int defaultPort = Config.getServer().getWebserverPort();
			serverPort = defaultPort <= 0 ? -1 : findFreePort(defaultPort);
			final Path worldRoot = minecraftServer.getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT);
			main = new Main(worldRoot.resolve("mtr"), worldRoot, serverPort, Config.getServer().getUseThreadedSimulation(), Config.getServer().getUseThreadedFileLoading(), webserverSetup, WORLD_ID_LIST.toArray(new String[0]));

			serverTick = 0;
			lastSavedMillis = System.currentTimeMillis();
			sendWorldTimeUpdate = () -> {
				if (canSendWorldTimeUpdate) {
					canSendWorldTimeUpdate = false;
					sendMessageC2S(
							OperationProcessor.SET_TIME,
							minecraftServer,
							null,
							new SetTime(
									(minecraftServer.overworld().getDayTime() + 6000) * SECONDS_PER_MC_HOUR,
									MILLIS_PER_MC_DAY,
									minecraftServer.getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_DAYLIGHT)
							),
							response -> canSendWorldTimeUpdate = true,
							SerializedDataBase.class
					);
				} else {
					Main.LOGGER.error("Transport Simulation Core not responding; stopping Minecraft server!");
					minecraftServer.halt(false);
					canSendWorldTimeUpdate = true; // In singleplayer, this gives the player opportunity to re-enter world.
				}
			};

			Init.LOGGER.info("Starting server as a {} server", isDedicatedServer ? "dedicated" : "non-dedicated");
			if (isDedicatedServer && Config.getServer().forceShutDownStrayThreads()) {
				StrayThreadManager.register(minecraftServer);
			}

			Main.CLIENT_NAME_RESOLVER = uuid -> {
				final ServerPlayer serverPlayerEntity = minecraftServer.getPlayerList().getPlayer(uuid);
				return serverPlayerEntity == null ? "" : serverPlayerEntity.getName().getString();
			};
		});

		LifecycleEvent.SERVER_STOPPING.register(server -> {
			if (main != null) {
				main.stop();
			}
			serverPort = 0;
			RIDING_PLAYERS.clear();
		});

		TickEvent.SERVER_PRE.register(server -> {
			if (sendWorldTimeUpdate != null && serverTick % (SECONDS_PER_MC_HOUR * 10) == 0) {
				sendWorldTimeUpdate.run();
			}

			ArrivalsCacheServer.tickAll();
			serverTick++;

			if (main != null) {
				if (!Config.getServer().getUseThreadedSimulation()) {
					main.manualTick();
				}

				final long currentMillis = System.currentTimeMillis();
				if (currentMillis - lastSavedMillis > AUTOSAVE_INTERVAL) {
					main.save();
					lastSavedMillis = currentMillis;
				}
			}

			RIDING_PLAYERS.values().forEach(Runnable::run);
		});

		TickEvent.SERVER_LEVEL_POST.register(level -> {
			final ServerLevel serverWorld = level;
			final RailActionModule railActionModule = RAIL_ACTION_MODULES.get(serverWorld);
			if (railActionModule != null) {
				railActionModule.tick();
			}

			if (main != null) {
				final String dimension = getWorldId(serverWorld);
				main.processMessagesS2C(WORLD_ID_LIST.indexOf(dimension), queueObject -> MinecraftOperationProcessor.process(queueObject, serverWorld, dimension));
			}
		});

		PlayerEvent.PLAYER_JOIN.register(player -> updatePlayer(player, false));
		PlayerEvent.PLAYER_QUIT.register(player -> RIDING_PLAYERS.remove(player.getUUID()));

		// Finish registration
		MtrRegistry.init();
	}

	public static void getRailActionModule(ServerLevel serverWorld, Consumer<RailActionModule> consumer) {
		final RailActionModule railActionModule = RAIL_ACTION_MODULES.get(serverWorld);
		if (railActionModule != null) {
			consumer.accept(railActionModule);
		}
	}

    @Nullable
    public static Main getSimulationMain() {
        return main;
    }

	/**
	 * @return the port of the webserver started by Transport Simulation Core, not the clientside webserver.
	 * <br>{@code 0} means the integrated server is not running
	 * <br>{@code -1} means the webserver is disabled
	 */
	public static int getServerPort() {
		return serverPort;
	}

	public static <T extends SerializedDataBase> void sendMessageC2S(String key, @Nullable MinecraftServer minecraftServer, @Nullable net.minecraft.world.level.Level world, SerializedDataBase data, @Nullable Consumer<T> consumer, @Nullable Class<T> responseDataClass) {
		if (main != null) {
			main.sendMessageC2S(world == null ? null : WORLD_ID_LIST.indexOf(getWorldId(world)), new QueueObject(key, data, consumer == null || minecraftServer == null ? null : responseData -> minecraftServer.execute(() -> consumer.accept(responseData)), responseDataClass));
		}
	}

	public static net.minecraft.core.BlockPos positionToNativeBlockPos(Position position) {
		return new net.minecraft.core.BlockPos((int) position.getX(), (int) position.getY(), (int) position.getZ());
	}

	public static net.minecraft.core.BlockPos newNativeBlockPos(double x, double y, double z) {
		return new net.minecraft.core.BlockPos(Mth.floor(x), Mth.floor(y), Mth.floor(z));
	}

	public static Position nativeBlockPosToPosition(net.minecraft.core.BlockPos blockPos) {
		return new Position(blockPos.getX(), blockPos.getY(), blockPos.getZ());
	}

	public static BlockPos positionToBlockPos(Position position) {
		return new BlockPos((int) position.getX(), (int) position.getY(), (int) position.getZ());
	}

	public static Position blockPosToPosition(BlockPos blockPos) {
		return new Position(blockPos.getX(), blockPos.getY(), blockPos.getZ());
	}

	public static BlockPos newBlockPos(double x, double y, double z) {
		return new BlockPos(Mth.floor(x), Mth.floor(y), Mth.floor(z));
	}

	public static boolean isChunkLoaded(Level world, BlockPos blockPos) {
		return world.hasChunkAt(blockPos);
	}

	public static void updateRidingEntity(ServerPlayer serverPlayerEntity, boolean dismount) {
		if (dismount) {
			RIDING_PLAYERS.remove(serverPlayerEntity.getUUID());
			updatePlayer(serverPlayerEntity, false);
		} else {
			RIDING_PLAYERS.put(serverPlayerEntity.getUUID(), () -> updatePlayer(serverPlayerEntity, true));
		}
	}

	public static String getWorldId(net.minecraft.world.level.Level world) {
		final net.minecraft.resources.ResourceLocation identifier = world.dimension().location();
		return String.format("%s/%s", identifier.getNamespace(), identifier.getPath());
	}

	public static int findFreePort(int startingPort) {
		for (int i = Math.max(1024, startingPort); i <= 65535; i++) {
			// Start with port 80, then search from 1025 onwards
			try (final ServerSocket serverSocket = new ServerSocket(i == 1024 ? 80 : i)) {
				final int port = serverSocket.getLocalPort();
				LOGGER.info("Found available port: {}", port);
				return port;
			} catch (Exception ignored) {
			}
		}
		return 0;
	}

	public static void openConnectionSafe(String url, Consumer<InputStream> callback, String... requestProperties) {
		try {
			final HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
			connection.setUseCaches(false);

			for (int i = 0; i < requestProperties.length / 2; i++) {
				connection.setRequestProperty(requestProperties[2 * i], requestProperties[2 * i + 1]);
			}

			try (final InputStream inputStream = connection.getInputStream()) {
				callback.accept(inputStream);
			} catch (Exception e) {
				Init.LOGGER.error("", e);
			}
		} catch (Exception e) {
			Init.LOGGER.error("", e);
		}
	}

	public static void openConnectionSafeJson(String url, Consumer<JsonElement> callback, String... requestProperties) {
		openConnectionSafe(url, inputStream -> {
			try (final InputStreamReader inputStreamReader = new InputStreamReader(inputStream, StandardCharsets.UTF_8)) {
				callback.accept(JsonParser.parseReader(inputStreamReader));
			} catch (Exception e) {
				Init.LOGGER.error("", e);
			}
		}, requestProperties);
	}

	public static void writeFromClient() {
		isDedicatedServer = false;
	}

	public static void createWebserverSetup(Consumer<Webserver> webserverSetup) {
		Init.webserverSetup = webserverSetup;
	}

	public static String randomString() {
		return Integer.toHexString(new Random().nextInt());
	}

	private static LiteralArgumentBuilder<CommandSourceStack> depotOperationCommand(String name, DepotOperation depotOperation) {
		return Commands.literal(name).requires(source -> source.hasPermission(2))
				.then(Commands.literal("allDepots").executes(context -> {
					context.getSource().sendSuccess(() -> Component.translatable(depotOperation.translationHolderAll.key), true);
					return depotOperationFromCommand(context.getSource().getLevel(), "", depotOperation);
				}))
				.then(Commands.literal("depot").then(Commands.argument("name", StringArgumentType.greedyString()).executes(context -> {
					final String filter = StringArgumentType.getString(context, "name");
					context.getSource().sendSuccess(() -> Component.translatable(depotOperation.translationHolderName.key, filter), true);
					return depotOperationFromCommand(context.getSource().getLevel(), filter, depotOperation);
				})));
	}

	private static int restoreWorldFromCommand(CommandContext<CommandSourceStack> context) {
		final CommandSourceStack source = context.getSource();
		final Path runPath = source.getServer().getServerDirectory().toPath();
		final Path worldDirectory = runPath.resolve(StringArgumentType.getString(context, "worldDirectory"));
		final Path backupDirectory = runPath.resolve(StringArgumentType.getString(context, "backupDirectory"));
		final boolean worldDirectoryExists = Files.isDirectory(worldDirectory);
		final boolean backupDirectoryExists = Files.isDirectory(backupDirectory);
		if (!worldDirectoryExists || !backupDirectoryExists) {
			source.sendFailure(Component.literal(backupDirectoryExists ? "Level directory not found" :
					worldDirectoryExists ? "Backup directory not found" : "Directories not found"));
			return -1;
		}
		try {
			if (main != null) {
				main.stop();
			}
			source.sendSuccess(() -> Component.literal(String.format("Restoring world backup from %s to %s...", backupDirectory, worldDirectory)), true);
			FileUtils.deleteDirectory(worldDirectory.toFile());
			source.sendSuccess(() -> Component.literal("Deleting world complete"), true);
			FileUtils.copyDirectory(backupDirectory.toFile(), worldDirectory.toFile());
			source.sendSuccess(() -> Component.literal("Restoring world backup complete"), true);
			System.exit(0);
			return 1;
		} catch (Exception e) {
			source.sendFailure(Component.literal("Restoring world backup failed"));
			LOGGER.error("", e);
			return -1;
		}
	}

	private static int depotOperationFromCommand(net.minecraft.world.level.Level world, String filter, DepotOperation depotOperation) {
		final DepotOperationByName depotOperationByName = new DepotOperationByName();
		depotOperationByName.setFilter(filter);
		sendMessageC2S(depotOperation.operation, world.getServer(), world, depotOperationByName, null, null);
		return 1;
	}

	private static void updatePlayer(ServerPlayer serverPlayerEntity, boolean isRiding) {
		serverPlayerEntity.fallDistance = 0;
		serverPlayerEntity.setNoGravity(isRiding);
		serverPlayerEntity.noPhysics = isRiding;
		((PlayerTeleportationStateAccessor) serverPlayerEntity).setInTeleportationState(isRiding);
	}

	private enum DepotOperation {
		GENERATE(TranslationProvider.COMMAND_MTR_GENERATE_ALL, TranslationProvider.COMMAND_MTR_GENERATE_FILTER, OperationProcessor.GENERATE_BY_DEPOT_NAME),
		CLEAR(TranslationProvider.COMMAND_MTR_CLEAR_ALL, TranslationProvider.COMMAND_MTR_CLEAR_FILTER, OperationProcessor.CLEAR_BY_DEPOT_NAME),
		INSTANT_DEPLOY(TranslationProvider.COMMAND_MTR_INSTANT_DEPLOY_ALL, TranslationProvider.COMMAND_MTR_INSTANT_DEPLOY_FILTER, OperationProcessor.INSTANT_DEPLOY_BY_DEPOT_NAME);

		private final TranslationProvider.TranslationHolder translationHolderAll;
		private final TranslationProvider.TranslationHolder translationHolderName;
		private final String operation;

		DepotOperation(TranslationProvider.TranslationHolder translationHolderAll, TranslationProvider.TranslationHolder translationHolderName, String operation) {
			this.translationHolderAll = translationHolderAll;
			this.translationHolderName = translationHolderName;
			this.operation = operation;
		}
	}
}
