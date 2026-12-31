package org.mtr.mod.client;

import org.mtr.core.data.SimplifiedRoute;
import org.mtr.core.data.SimplifiedRoutePlatform;
import org.mtr.libraries.it.unimi.dsi.fastutil.ints.Int2ObjectAVLTreeMap;
import org.mtr.libraries.it.unimi.dsi.fastutil.ints.IntAVLTreeSet;
import org.mtr.libraries.it.unimi.dsi.fastutil.ints.IntArrayList;
import org.mtr.libraries.it.unimi.dsi.fastutil.longs.LongArrayList;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.ObjectArrayList;
import org.mtr.libraries.it.unimi.dsi.fastutil.objects.ObjectIntImmutablePair;

/** Shared topology for branched route maps, with coordinates in map units. */
public final class RouteMapLayout {
	public final ObjectArrayList<Int2ObjectAVLTreeMap<StationPosition>> positions;
	public final IntAVLTreeSet colors;
	public final int[] colorIndices;
	public final float[] bounds;
	public final float xOffset;

	public RouteMapLayout(ObjectArrayList<ObjectIntImmutablePair<SimplifiedRoute>> routeDetails, boolean flip) {
		final int routeCount = routeDetails.size();
		if (routeCount == 0) throw new IllegalArgumentException("Route map requires at least one route");
		final ObjectArrayList<LongArrayList> stationsIdsBefore = new ObjectArrayList<>();
		final ObjectArrayList<LongArrayList> stationsIdsAfter = new ObjectArrayList<>();
		positions = new ObjectArrayList<>();
		colors = new IntAVLTreeSet();
		colorIndices = new int[routeCount];
		int colorIndex = -1;
		int previousColor = -1;
		for (int routeIndex = 0; routeIndex < routeCount; routeIndex++) {
			stationsIdsBefore.add(new LongArrayList());
			stationsIdsAfter.add(new LongArrayList());
			positions.add(new Int2ObjectAVLTreeMap<>());

			final ObjectIntImmutablePair<SimplifiedRoute> routeDetail = routeDetails.get(routeIndex);
			final ObjectArrayList<SimplifiedRoutePlatform> simplifiedRoutePlatforms = routeDetail.left().getPlatforms();
			final int currentIndex = routeDetail.rightInt();
			for (int stationIndex = 0; stationIndex < simplifiedRoutePlatforms.size(); stationIndex++) {
				if (stationIndex != currentIndex) {
					final long stationId = simplifiedRoutePlatforms.get(stationIndex).getStationId();
					if (stationIndex < currentIndex) {
				stationsIdsBefore.get(stationsIdsBefore.size() - 1).add(0, stationId);
					} else {
				stationsIdsAfter.get(stationsIdsAfter.size() - 1).add(stationId);
					}
				}
			}

			final int color = routeDetail.left().getColor();
			colors.add(color);
			if (color != previousColor) {
				colorIndex++;
				previousColor = color;
			}
			colorIndices[routeIndex] = colorIndex;
		}

		for (int routeIndex = 0; routeIndex < routeCount; routeIndex++) {
			positions.get(routeIndex).put(0, new StationPosition(0, getLineOffset(routeIndex, colorIndices), true));
		}

		bounds = new float[3];
		setup(positions, flip ? stationsIdsBefore : stationsIdsAfter, colorIndices, bounds, flip, true);
		xOffset = bounds[0] + 0.5F;
		setup(positions, flip ? stationsIdsAfter : stationsIdsBefore, colorIndices, bounds, !flip, false);
	}

	private static void setup(ObjectArrayList<Int2ObjectAVLTreeMap<StationPosition>> stationPositions, ObjectArrayList<LongArrayList> stationsIdLists, int[] colorIndices, float[] bounds, boolean passed, boolean reverse) {
		final int passedMultiplier = passed ? -1 : 1;
		final int reverseMultiplier = reverse ? -1 : 1;
		bounds[0] = 0;

		final LongArrayList commonStationIds = new LongArrayList();
		stationsIdLists.get(0).forEach(stationId -> {
			if (stationId != 0 && !commonStationIds.contains(stationId) && stationsIdLists.stream().allMatch(stationsIds -> stationsIds.contains(stationId))) {
				commonStationIds.add(stationId);
			}
		});

		int positionXOffset = 0;
		final int routeCount = stationsIdLists.size();
		final int[] traverseIndex = new int[routeCount];
		for (int commonStationIndex = 0; commonStationIndex <= commonStationIds.size(); commonStationIndex++) {
			final boolean lastStation = commonStationIndex == commonStationIds.size();
			final long commonStationId = lastStation ? -1 : commonStationIds.getLong(commonStationIndex);

			int intermediateSegmentsMaxCount = 0;
			final int[] intermediateSegmentsCounts = new int[routeCount];
			for (int routeIndex = 0; routeIndex < routeCount; routeIndex++) {
				intermediateSegmentsCounts[routeIndex] = (lastStation ? stationsIdLists.get(routeIndex).size() : stationsIdLists.get(routeIndex).indexOf(commonStationId) + 1) - traverseIndex[routeIndex];
				intermediateSegmentsMaxCount = Math.max(intermediateSegmentsMaxCount, intermediateSegmentsCounts[routeIndex]);
			}

			final IntArrayList routesIndicesInSection = new IntArrayList();
			for (int routeIndex = 0; routeIndex < routeCount; routeIndex++) {
				if (!lastStation || intermediateSegmentsCounts[routeIndex] > 0) {
					routesIndicesInSection.add(routeIndex);
				}
			}

			for (int routeIndex = 0; routeIndex < routeCount; routeIndex++) {
				if (intermediateSegmentsCounts[routeIndex] > 0) {
					final float increment = (float) intermediateSegmentsMaxCount / intermediateSegmentsCounts[routeIndex];
					for (int j = 0; j < intermediateSegmentsCounts[routeIndex] - (lastStation ? 0 : 1); j++) {
						final float stationX = positionXOffset + increment * (j + 1);
						bounds[0] = Math.max(bounds[0], stationX / 2);
						final float stationY = routesIndicesInSection.indexOf(routeIndex) - (routesIndicesInSection.size() - 1) / 2F + getLineOffset(routeIndex, colorIndices);
						bounds[1] = Math.min(bounds[1], stationY);
						bounds[2] = Math.max(bounds[2], stationY);
						stationPositions.get(routeIndex).put(passedMultiplier * (j + traverseIndex[routeIndex] + 1), new StationPosition(reverseMultiplier * stationX / 2, stationY, false));
					}
					traverseIndex[routeIndex] += intermediateSegmentsCounts[routeIndex];
				}
			}

			if (!lastStation) {
				positionXOffset += intermediateSegmentsMaxCount;
				for (int routeIndex = 0; routeIndex < routeCount; routeIndex++) {
					final float stationY = getLineOffset(routeIndex, colorIndices);
					bounds[1] = Math.min(bounds[1], stationY);
					bounds[2] = Math.max(bounds[2], stationY);
					stationPositions.get(routeIndex).put(passedMultiplier * traverseIndex[routeIndex], new StationPosition(reverseMultiplier * positionXOffset / 2F, stationY, true));
				}
				bounds[0] = positionXOffset / 2F;
			}
		}
	}

	private static float getLineOffset(int routeIndex, int[] colorIndices) {
		return 3F / 16 * (colorIndices[routeIndex] - colorIndices[colorIndices.length - 1] / 2F);
	}

	public static final class StationPosition {

		public final float x;
		public final float y;
		public final boolean isCommon;

		StationPosition(float x, float y, boolean isCommon) {
			this.x = x;
			this.y = y;
			this.isCommon = isCommon;
		}
	}

}
