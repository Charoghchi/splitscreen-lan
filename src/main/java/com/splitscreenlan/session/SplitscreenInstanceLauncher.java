package com.splitscreenlan.session;

import com.splitscreenlan.SplitscreenLanClient;
import com.splitscreenlan.config.PlayerInputProfile;

import java.io.File;
import java.lang.management.ManagementFactory;
import java.util.ArrayList;
import java.util.List;

/**
 * Launches secondary local Minecraft client instances (P2..P4) using the exact same JVM,
 * classpath, and modpack configuration as the Host (P1), passing custom username, slot index,
 * and auto-join LAN address so players drop straight into the world side-by-side.
 */
public final class SplitscreenInstanceLauncher {
    private SplitscreenInstanceLauncher() {
    }

    public static boolean launchPlayerInstance(int targetSlot, PlayerInputProfile profile, int lanPort) {
        try {
            String javaBin = System.getProperty("java.home") + File.separator + "bin" + File.separator + "java";
            String classpath = System.getProperty("java.class.path");
            String mainClass = detectMainClass();
            String username = (profile != null && profile.getPlayerName() != null && !profile.getPlayerName().isBlank())
                    ? profile.getPlayerName()
                    : ("Player" + (targetSlot + 1));

            List<String> cmd = new ArrayList<>();
            cmd.add(javaBin);

            // Preserve essential JVM arguments while capping child RAM (-Xms512M -Xmx1G) to stay lightweight
            for (String vmArg : ManagementFactory.getRuntimeMXBean().getInputArguments()) {
                if (vmArg.startsWith("-Dsplitscreen.")
                        || vmArg.startsWith("-Xmx")
                        || vmArg.startsWith("-Xms")) {
                    continue;
                }
                cmd.add(vmArg);
            }
            cmd.add("-Xms512M");
            cmd.add("-Xmx1G");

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
            pb.start();

            SplitscreenLanClient.LOGGER.info(
                    "Launched Splitscreen P{} ('{}') targeting LAN port {}.",
                    targetSlot + 1,
                    username,
                    lanPort
            );
            return true;
        } catch (Throwable t) {
            SplitscreenLanClient.LOGGER.error("Failed to launch Splitscreen player instance: {}", t.getMessage(), t);
            return false;
        }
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
