package org.mtr.core.timetable;

import org.mtr.core.simulation.Simulator;

import java.util.Map;
import java.util.WeakHashMap;

public final class WorkspaceUpdates {
    private WorkspaceUpdates() {}

    // Weak keys avoid retaining stopped worlds; access also comes from HTTP threads.
    private static final Map<Simulator, Long> revisions = new WeakHashMap<>();

    public static synchronized void changed(Simulator simulator) {
        revisions.put(simulator, revisions.getOrDefault(simulator, 0L) + 1);
    }

    public static synchronized long revision(Simulator simulator) {
        return revisions.getOrDefault(simulator, 0L);
    }

}
