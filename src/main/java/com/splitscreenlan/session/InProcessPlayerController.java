package com.splitscreenlan.session;

import com.haku.hakulib.input.InputState;
import com.splitscreenlan.SplitscreenLanClient;
import com.splitscreenlan.input.InputRouter;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.phys.Vec3;

/**
 * Drives in-process split-screen players (P2..P4) inside the local IntegratedServer
 * using Minecraft's own native LivingEntity.travel(...) and ServerPlayer Input pipeline.
 *
 * This gives 100% authentic Minecraft physics automatically:
 * - Water swimming, diving, and water-edge climb-out
 * - Ladders, vines, scaffolding (onClimbable)
 * - Riding & steering boats, horses, minecarts, and dismounting with Sneak
 * - Ice, soul sand, cobwebs, honey blocks, stairs, slabs, sprint-jumping, and gravity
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
                    player.yBodyRot = newYaw;
                }

                // 2. Feed native ServerPlayer client input (drives boats, horses, vehicles, etc.)
                Input nativeInput = new Input(
                        forward > 0.1f,
                        forward < -0.1f,
                        strafe > 0.1f,
                        strafe < -0.1f,
                        jump,
                        sneak,
                        sprint
                );
                player.setLastClientInput(nativeInput);
                player.setShiftKeyDown(sneak);
                player.setJumping(jump);

                boolean isSprinting = sprint && forward > 0.2f && !sneak;
                player.setSprinting(isSprinting);

                // 3. Vehicle riding & dismounting (boats, horses, minecarts)
                if (player.isPassenger()) {
                    if (sneak) {
                        player.stopRiding();
                    }
                    return;
                }

                // 4. Native LivingEntity physics: handles water, ladders, vines, ice, stairs, cobwebs, gravity
                player.setSpeed(isSprinting ? 0.13f : 0.10f);
                player.xxa = strafe;
                player.zza = forward;

                if (jump) {
                    if (player.isInWater() || player.isInLava()) {
                        player.setDeltaMovement(player.getDeltaMovement().add(0.0, 0.04, 0.0));
                    } else if (player.onGround()) {
                        player.jumpFromGround();
                    }
                }

                player.travel(new Vec3(strafe, 0.0, forward));
            });
        }
    }
}
