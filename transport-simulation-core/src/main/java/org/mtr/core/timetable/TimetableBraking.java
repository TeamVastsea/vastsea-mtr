package org.mtr.core.timetable;

import org.mtr.core.data.PathData;

import java.util.List;

public final class TimetableBraking {
    private TimetableBraking() {}

    // Speeds are measured in metres per millisecond, distances in metres.
    public static double approachSpeed(double limit, double distance, double deceleration) {
        return Math.sqrt(limit * limit + 2 * deceleration * Math.max(0, distance));
    }

    public static double railSpeed(PathData path) {
        var from = path.reversePositions ? path.getOrderedPosition2() : path.getOrderedPosition1();
        return path.getRail() == null ? 0 : path.getRail().getSpeedLimitMetersPerMillisecond(from);
    }

    private static final ThreadLocal<Workspace> WORKSPACE = ThreadLocal.withInitial(Workspace::new);

    /** Numeric path snapshot, owned by one journey and never modified after construction. */
    static final class Profile {
        private final double[] starts;
        private final double[] ends;
        private final double[] limits;
        private final boolean[] reversals;

        Profile(List<PathData> rails) {
            int size = rails.size();
            starts = new double[size];
            ends = new double[size];
            limits = new double[size];
            reversals = new boolean[size];
            for (int i = 0; i < size; i++) {
                PathData rail = rails.get(i);
                starts[i] = rail.getStartDistance();
                ends[i] = rail.getEndDistance();
                limits[i] = railSpeed(rail);
                reversals[i] = i > 0 && rails.get(i - 1).isOppositeRail(rail);
            }
        }

        long travelMillis(double from, double to, double speed, double cruise,
                          double length, double acceleration, double deceleration) {
            return travelMillis(starts.length, from, to, speed, cruise, length, acceleration, deceleration);
        }

        // During construction, later legs must not affect the preceding leg's terminal braking.
        long travelMillis(int railCount, double from, double to, double speed, double cruise,
                          double length, double acceleration, double deceleration) {
            if (to <= from) return 0;
            Workspace work = WORKSPACE.get();
            work.ensureCapacity(railCount);
            int low = 0;
            int high = railCount;
            while (low < high) {
                int middle = (low + high) >>> 1;
                if (starts[middle] <= from) low = middle + 1;
                else high = middle;
            }
            int count = 0;
            for (int i = Math.max(0, low - 1); i < railCount && starts[i] < to; i++) {
                if (reversals[i] && from <= starts[i]) from = starts[i] + length;
                double span = Math.min(to, ends[i]) - Math.max(from, starts[i]);
                if (span <= 0) continue;
                work.lengths[count] = span;
                work.limits[count] = Math.max(0.00001, Math.min(cruise, limits[i]));
                work.turns[count] = i + 1 < railCount && reversals[i + 1];
                count++;
            }
            return work.travelMillis(count, speed, acceleration, deceleration);
        }
    }

    private static final class Workspace {
        double[] lengths = new double[0];
        double[] limits = new double[0];
        boolean[] turns = new boolean[0];
        double[] entry = new double[1];

        void ensureCapacity(int size) {
            if (lengths.length >= size) return;
            int capacity = Math.max(size, Math.max(16, lengths.length * 2));
            lengths = new double[capacity];
            limits = new double[capacity];
            turns = new boolean[capacity];
            entry = new double[capacity + 1];
        }

        long travelMillis(int count, double speed, double acceleration, double deceleration) {
            entry[count] = 0;
            for (int i = count - 1; i >= 0; i--) {
                entry[i] = Math.min(limits[i], approachSpeed(turns[i] ? 0 : entry[i + 1], lengths[i], deceleration));
            }
            double time = 0;
            for (int i = 0; i < count; i++) {
                speed = Math.min(speed, entry[i]);
                double end = turns[i] ? 0 : Math.min(entry[i + 1], approachSpeed(speed, lengths[i], acceleration));
                double peak = Math.min(limits[i], Math.sqrt((2 * acceleration * deceleration * lengths[i]
                        + deceleration * speed * speed + acceleration * end * end) / (acceleration + deceleration)));
                double accelerating = Math.max(0, (peak - speed) / acceleration);
                double braking = Math.max(0, (peak - end) / deceleration);
                double cruising = lengths[i] - (peak + speed) / 2 * accelerating - (peak + end) / 2 * braking;
                time += accelerating + braking + Math.max(0, cruising) / peak;
                speed = end;
            }
            return (long) Math.ceil(time);
        }
    }

    static long travelMillis(List<PathData> rails, double from, double to, double speed, double cruise,
                             double length, double acceleration, double deceleration) {
        if (to <= from) return 0;
        return new Profile(rails).travelMillis(from, to, speed, cruise, length, acceleration, deceleration);
    }
}
