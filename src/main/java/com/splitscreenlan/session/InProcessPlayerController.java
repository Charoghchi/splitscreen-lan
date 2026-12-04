package com.splitscreenlan.session;

import com.haku.hakulib.input.InputState;
import com.splitscreenlan.SplitscreenLanClient;
import com.splitscreenlan.input.InputRouter;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * Drives in-process split-screen players (P2..P4) inside the local IntegratedServer
 * using each player's independent InputState (SDL3 Gamepad / Generic Joystick).
 */
public final class InProcessPlayerController {
    private InProcessPlayerController() {
    }

    public static void tickAll(Minecraft client) {
        if (client == null || client.level == null) {
            return;
        }
        IntegratedServer server = client.getSingleplayerServer();
        if (server == null) {
            return;
        }

        InProcessSessionManager manager = SplitscreenLanClient.getSessionManager().getInProcessSessionManager();
        InputRouter inputRouter = SplitscreenLanClient.getInputRouter();

        for (InProcessPlayerSession session : manager.getActiveSessions()) {
            if (!session.isActive() || session.getSlotIndex() <= 0) {
                continue;
            }
            InputState state = inputRouter.getState(session.getSlotIndex());
            String username = session.getUsername();

            float forward = state.moveForward;
            float strafe = state.moveStrafe;
            float lookX = state.lookDeltaX;
            float lookY = state.lookDeltaY;
            boolean jump = state.jump;
            boolean sneak = state.sneak;
            boolean sprint = state.sprint;

            server.execute(() -> {
                ServerPlayer player = server.getPlayerList().getPlayerByName(username);
                if (player == null || !player.isAlive()) {
                    return;
                }

                // 1. Camera yaw / pitch rotation from Right Stick
                if (Math.abs(lookX) > 0.001f || Math.abs(lookY) > 0.001f) {
                    float newYaw = player.getYRot() + lookX * 1.5f;
                    float newPitch = Mth.clamp(player.getXRot() + lookY * 1.5f, -90.0f, 90.0f);
                    player.setYRot(newYaw);
                    player.setXRot(newPitch);
                    player.setYHeadRot(newYaw);
                }

                // 2. Sneak & Sprint flags
                player.setShiftKeyDown(sneak);
                player.setSprinting(sprint && forward > 0.2f && !sneak);

                // 3. Horizontal movement relative to player's facing yaw
                if (Math.abs(forward) > 0.05f || Math.abs(strafe) > 0.05f) {
                    float yawRad = player.getYRot() * Mth.DEG_TO_RAD;
                    double sin = Mth.sin(yawRad);
                    double cos = Mth.cos(yawRad);
                    double speed = sneak ? 0.08 : (sprint ? 0.28 : 0.21);

                    double dx = (strafe * cos - forward * sin) * speed;
                    double dz = (forward * cos + strafe * sin) * speed;
                    Vec3 vel = player.getDeltaMovement();
                    player.setDeltaMovement(dx, vel.y, dz);
                    player.hurtMarked = true;
                }

                // 4. Jump when on ground
                if (jump && player.onGround()) {
                    Vec3 vel = player.getDeltaMovement();
                    player.setDeltaMovement(vel.x, 0.42, vel.z);
                    player.hurtMarked = true;
                }
            });
        }
    }
}
