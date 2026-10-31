package com.hooman.hypercrown.weapon;

import net.minecraft.server.level.ServerLevel;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/** Everything a forged weapon has left running in the world: strikes on a fuse, black holes, shockwaves. */
public final class WeaponTasks {
    /** Runs once per tick in its level. */
    public interface Task {
        ServerLevel level();
        /** Returns true once the task has finished. */
        boolean tick();
        /** The server is stopping: anything held back goes back into the world. */
        default void release() {}
    }

    private static final List<Task> TASKS = new ArrayList<>();

    private WeaponTasks() {}

    public static void add(Task task) { TASKS.add(task); }

    public static void tick(ServerLevel level) {
        // Tasks may start other tasks while ticking, so these run over a copy.
        List<Task> finished = new ArrayList<>();
        for (Task task : new ArrayList<>(TASKS))
            if (task.level() == level && task.tick()) finished.add(task);
        TASKS.removeAll(finished);
        DeferredStrikes.tick(level);
    }

    public static void releaseAll() {
        for (Iterator<Task> tasks = TASKS.iterator(); tasks.hasNext(); ) {
            tasks.next().release();
            tasks.remove();
        }
        DeferredStrikes.clear();
    }
}
