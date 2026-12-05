package com.splitscreenlan.session;

import com.haku.hakulib.input.InputState;
import com.splitscreenlan.SplitscreenLanClient;
import com.splitscreenlan.input.InputRouter;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.phys.Vec3;

/**
 * Drives in-process split-screen players (P2..P4) inside the local IntegratedServer
 * using each player's independent InputState (SDL3 Gamepad / Generic Joystick),
 * with full water swimming, water-edge climb-out, jumping, sprinting, and gravity.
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

                boolean inWater = player.isInWater() || player.isInLava();

                // 2. Sneak, Sprint & Swim flags
                player.setShiftKeyDown(sneak);
                boolean isSprinting = sprint && forward > 0.2f && !sneak;
                player.setSprinting(isSprinting);
                player.setSwimming(inWater && isSprinting);

                // 3. Horizontal movement
                double dx = 0.0;
                double dz = 0.0;
                if (Math.abs(forward) > 0.05f || Math.abs(strafe) > 0.05f) {
                    float yawRad = player.getYRot() * Mth.DEG_TO_RAD;
                    double sin = Mth.sin(yawRad);
                    double cos = Mth.cos(yawRad);
                    double speed;
                    if (inWater) {
                        speed = isSprinting ? 0.22 : 0.14;
                    } else {
                        speed = sneak ? 0.08 : (isSprinting ? 0.28 : 0.21);
                    }
                    dx = (strafe * cos - forward * sin) * speed;
                    dz = (forward * cos + strafe * sin) * speed;
                }

                // 4. Vertical physics: Swimming, Water-Edge Climb-Out, Jump & Gravity
                double dy = player.getDeltaMovement().y;
                if (inWater) {
                    player.resetFallDistance();
                    if (player.horizontalCollision && (jump || forward > 0.2f)) {
                        // Authentic Minecraft water-edge hop so player climbs cleanly onto land blocks
                        dy = 0.36;
                    } else if (jump) {
                        // Swim upward smoothly toward surface
                        dy = Math.min(0.24, dy + 0.08);
                    } else if (sneak) {
                        // Dive downward
                        dy = Math.max(-0.20, dy - 0.06);
                    } else if (isSprinting && Math.abs(forward) > 0.2f) {
                        // Directional swimming following camera pitch
                        double lookYDir = -Math.sin(player.getXRot() * Mth.DEG_TO_RAD);
                        dy = Mth.clamp(lookYDir * 0.20, -0.18, 0.20);
                    } else {
                        // Gentle water drag & buoyancy
                        dy = Math.max(-0.08, dy * 0.8 - 0.015);
                    }
                } else {
                    if (jump && player.onGround()) {
                        dy = 0.42;
                    } else if (!player.onGround()) {
                        dy = Math.max(-0.8, dy - 0.08);
                    } else {
                        dy = 0.0;
                    }
                }

                player.setDeltaMovement(dx, dy, dz);
                player.move(MoverType.SELF, new Vec3(dx, dy, dz));
            });
        }
    }
}
