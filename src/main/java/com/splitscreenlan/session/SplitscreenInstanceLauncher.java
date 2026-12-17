package com.splitscreenlan.session;

import com.splitscreenlan.SplitscreenLanClient;
import com.splitscreenlan.config.PlayerInputProfile;

import java.io.File;
import java.lang.management.ManagementFactory;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Launches secondary local Minecraft client instances (P2..P4) using the exact same JVM,
 * classpath, and modpack configuration as the Host (P1), passing custom username, slot index,
 * and auto-join LAN address so players drop straight into the world side-by-side.
 *
 * Includes strict anti-duplicate guards, ultra-low-RAM JVM flags, and shutdown cleanup so
 * child processes never leak RAM or crash low-memory systems.
 */
public final class SplitscreenInstanceLauncher {
    private static final Map<Integer, Process> ACTIVE_CHILD_PROCESSES = new ConcurrentHashMap<>();
    private static volatile boolean shutdownHookRegistered = false;

    private SplitscreenInstanceLauncher() {
    }

    public static boolean isSlotRunning(int targetSlot) {
        Process existing = ACTIVE_CHILD_PROCESSES.get(targetSlot);
        if (existing != null && existing.isAlive()) {
            return true;
        }
        ACTIVE_CHILD_PROCESSES.remove(targetSlot);
        return false;
    }

    /**
     * Kills the child process for one slot, if it is still alive. Used when a guest window never
     * connects and the slot has to be rolled back.
     */
    public static void stopSlot(int targetSlot) {
        Process process = ACTIVE_CHILD_PROCESSES.remove(targetSlot);
        if (process != null && process.isAlive()) {
            process.destroy();
        }
    }

    public static void stopAllChildProcesses() {
        for (Map.Entry<Integer, Process> entry : ACTIVE_CHILD_PROCESSES.entrySet()) {
            Process p = entry.getValue();
            if (p != null && p.isAlive()) {
                p.destroy();
            }
        }
        ACTIVE_CHILD_PROCESSES.clear();
    }

    public static boolean launchPlayerInstance(int targetSlot, PlayerInputProfile profile, int lanPort) {
        // Prevent duplicate JVM launches for the same slot
        if (isSlotRunning(targetSlot)) {
            SplitscreenLanClient.LOGGER.info("Splitscreen P{} is already running; skipping duplicate launch.", targetSlot + 1);
            return false;
        }

        // Guard against out-of-memory crashes by checking available system RAM
        long freeSystemBytes = getFreeSystemMemoryBytes();
        if (freeSystemBytes > 0 && freeSystemBytes < 1024L * 1024L * 1024L) {
            SplitscreenLanClient.LOGGER.warn(
                    "Aborting Splitscreen P{} launch: only {} MB free system RAM available (need at least 1024 MB).",
                    targetSlot + 1,
                    freeSystemBytes / (1024L * 1024L)
            );
            return false;
        }

        registerShutdownHook();

        try {
            String javaBin = System.getProperty("java.home") + File.separator + "bin" + File.separator + "java";
            String classpath = System.getProperty("java.class.path");
            String mainClass = detectMainClass();
            String username = (profile != null && profile.getPlayerName() != null && !profile.getPlayerName().isBlank())
                    ? profile.getPlayerName()
                    : ("Player" + (targetSlot + 1));

            List<String> cmd = new ArrayList<>();
            cmd.add(javaBin);

            // Preserve essential JVM arguments while stripping host RAM/GC flags
            for (String vmArg : ManagementFactory.getRuntimeMXBean().getInputArguments()) {
                if (vmArg.startsWith("-Dsplitscreen.")
                        || vmArg.startsWith("-Xmx")
                        || vmArg.startsWith("-Xms")
                        || vmArg.startsWith("-Xmn")
                        || vmArg.startsWith("-XX:MaxRAM")
                        || vmArg.startsWith("-XX:InitialRAM")
                        || vmArg.startsWith("-XX:MaxMetaspaceSize")
                        || vmArg.startsWith("-XX:+UseG1GC")
                        || vmArg.startsWith("-XX:+UseZGC")
                        || vmArg.startsWith("-XX:+UseShenandoahGC")) {
                    continue;
                }
                cmd.add(vmArg);
            }

            // Guest heap is configurable in Splitscreen Settings. It used to default to 768 MB with
            // SerialGC, which kept a modern client in permanent garbage collection and dropped the
            // guest window to a few frames per second.
            int maxRamMb = SplitscreenLanClient.getConfig().getChildMaxRamMb();
            cmd.add("-Xms512M");
            cmd.add("-Xmx" + maxRamMb + "M");
            cmd.add("-XX:MaxMetaspaceSize=256M");
            cmd.add("-XX:+UseG1GC");
            cmd.add("-XX:+ParallelRefProcEnabled");
            cmd.add("-XX:MaxGCPauseMillis=50");

            cmd.add("-Dsplitscreen.slot=" + targetSlot);
            if (lanPort > 0) {
                cmd.add("-Dsplitscreen.autojoin=127.0.0.1:" + lanPort);
            }
            cmd.add("-cp");
            cmd.add(classpath);
            cmd.add(mainClass);

            // Reconstruct game arguments, overriding --username for the new player
            String sunCommand = System.getProperty("sun.java.command", "");
            String[] tokens = sunCommand.split("\\s+");
            boolean replacedUsername = false;
            for (int i = 1; i < tokens.length; i++) {
                if ("--username".equals(tokens[i]) && i + 1 < tokens.length) {
                    cmd.add("--username");
                    cmd.add(username);
                    replacedUsername = true;
                    i++;
                } else {
                    cmd.add(tokens[i]);
                }
            }
            if (!replacedUsername) {
                cmd.add("--username");
                cmd.add(username);
            }

            ProcessBuilder pb = new ProcessBuilder(cmd);
            pb.directory(new File(System.getProperty("user.dir")));
            pb.inheritIO();
            Process process = pb.start();
            ACTIVE_CHILD_PROCESSES.put(targetSlot, process);

            SplitscreenLanClient.LOGGER.info(
                    "Launched Splitscreen P{} ('{}') targeting LAN port {} with -Xmx{}M.",
                    targetSlot + 1,
                    username,
                    lanPort,
                    maxRamMb
            );
            return true;
        } catch (Throwable t) {
            SplitscreenLanClient.LOGGER.error("Failed to launch Splitscreen player instance: {}", t.getMessage(), t);
            return false;
        }
    }

    private static void registerShutdownHook() {
        if (shutdownHookRegistered) {
            return;
        }
        shutdownHookRegistered = true;
        Runtime.getRuntime().addShutdownHook(new Thread(SplitscreenInstanceLauncher::stopAllChildProcesses, "splitscreen-child-cleanup"));
    }

    private static long getFreeSystemMemoryBytes() {
        try {
            var osBean = ManagementFactory.getOperatingSystemMXBean();
            if (osBean instanceof com.sun.management.OperatingSystemMXBean sunOs) {
                return sunOs.getFreeMemorySize();
            }
        } catch (Throwable ignored) {
        }
        return -1L;
    }

    private static String detectMainClass() {
        String sunCommand = System.getProperty("sun.java.command", "");
        if (!sunCommand.isBlank()) {
            String first = sunCommand.split("\\s+")[0];
            if (!first.isBlank()) {
                return first;
            }
        }
        return "net.fabricmc.loader.impl.launch.knot.KnotClient";
    }
}
