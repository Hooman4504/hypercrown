package com.hooman.hypercrown.client;

import com.mojang.logging.LogUtils;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

/**
 * Whether this client is watching a replay rather than playing. A replay mod plays the recorded server packets back,
 * so a screen the server opened while recording (the starter gem's awakening, the coordinate map, the ban board, the
 * crown's intro) would open again on top of the replay and stay there, with nobody to answer it. The handlers that
 * open those ask here first.
 *
 * <p>Knows Flashback ({@code Flashback.isInReplay()}) and the ReplayMod ports (ReForgedPlay and the like:
 * {@code ReplayModReplay.instance.getReplayHandler() != null}). Both are looked up by name, so neither is needed.
 */
public final class ReplayGuard {
    private ReplayGuard() {}

    private static final MethodHandle FLASHBACK = staticMethod("com.moulberry.flashback.Flashback", "isInReplay",
            MethodType.methodType(boolean.class));
    private static final MethodHandle REPLAYMOD_INSTANCE = staticGetter("com.replaymod.replay.ReplayModReplay", "instance");
    private static final MethodHandle REPLAYMOD_HANDLER = virtualMethod("com.replaymod.replay.ReplayModReplay", "getReplayHandler");

    public static boolean inReplay() {
        try {
            if (FLASHBACK != null && (boolean) FLASHBACK.invoke()) return true;
            if (REPLAYMOD_INSTANCE != null && REPLAYMOD_HANDLER != null) {
                Object replayMod = REPLAYMOD_INSTANCE.invoke();
                if (replayMod != null && REPLAYMOD_HANDLER.invoke(replayMod) != null) return true;
            }
        } catch (Throwable t) {
            LogUtils.getLogger().debug("Could not ask the replay mod whether a replay is open", t);
        }
        return false;
    }

    private static Class<?> find(String name) {
        try {
            return Class.forName(name, false, ReplayGuard.class.getClassLoader());
        } catch (ClassNotFoundException | LinkageError e) {
            return null;
        }
    }

    private static MethodHandle staticMethod(String owner, String name, MethodType type) {
        Class<?> c = find(owner);
        if (c == null) return null;
        try {
            return MethodHandles.publicLookup().findStatic(c, name, type);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    private static MethodHandle staticGetter(String owner, String name) {
        Class<?> c = find(owner);
        if (c == null) return null;
        try {
            return MethodHandles.publicLookup().unreflectGetter(c.getField(name));
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    private static MethodHandle virtualMethod(String owner, String name) {
        Class<?> c = find(owner);
        if (c == null) return null;
        try {
            return MethodHandles.publicLookup().unreflect(c.getMethod(name));
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }
}
