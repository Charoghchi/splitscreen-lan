package com.splitscreenlan.session;

import com.haku.hakulib.input.InputState;
import com.splitscreenlan.SplitscreenLanClient;
import com.splitscreenlan.input.InputRouter;
import net.minecraft.client.Minecraft;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Drives in-process split-screen players (P2..P4) inside the local IntegratedServer
 * using Minecraft's native LivingEntity.travel(), ServerPlayer Input pipeline,
 * and full block/entity interaction (attack, mine, place, mount boats/horses, hotbar scroll).
 */
public final class InProcessPlayerController {
    private static final Map<Integer, Integer> ACTION_COOLDOWNS = new ConcurrentHashMap<>();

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
            int slot = session.getSlotIndex();
            InputState state = inputRouter.getState(slot);
            String username = session.getUsername();

            float forward = state.moveForward;
            float strafe = state.moveStrafe;
            float lookX = state.lookDeltaX;
            float lookY = state.lookDeltaY;
            boolean jump = state.jump;
            boolean sneak = state.sneak;
            boolean sprint = state.sprint;
            boolean attack = state.attack;
            boolean useItem = state.useItem;
            int hotbarDelta = state.hotbarDelta;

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

                // 4. Attack / Mine (R2) and Use / Place / Mount Boat or Horse (L2)
                int cooldown = ACTION_COOLDOWNS.getOrDefault(slot, 0);
                if (cooldown > 0) {
                    ACTION_COOLDOWNS.put(slot, cooldown - 1);
                } else if (attack || useItem) {
                    handleInteraction(player, attack, useItem);
                    ACTION_COOLDOWNS.put(slot, 5);
                }

                // 5. Vehicle riding & dismounting (boats, horses, minecarts)
                if (player.isPassenger()) {
                    if (sneak) {
                        player.stopRiding();
                    }
                    return;
                }

                // 6. Native LivingEntity physics with authentic player movement speed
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

    private static void handleInteraction(ServerPlayer player, boolean attack, boolean useItem) {
        double reach = 4.5;
        Vec3 eyePos = player.getEyePosition();
        Vec3 lookVec = player.getLookAngle();
        Vec3 endPos = eyePos.add(lookVec.scale(reach));
        AABB searchBox = player.getBoundingBox().expandTowards(lookVec.scale(reach)).inflate(1.0);

        Entity target = null;
        double bestDistSq = reach * reach;
        for (Entity candidate : player.level().getEntities(player, searchBox, e -> !e.isSpectator() && e.isPickable())) {
            AABB box = candidate.getBoundingBox().inflate(0.3);
            var hitOpt = box.clip(eyePos, endPos);
            if (hitOpt.isPresent()) {
                double distSq = eyePos.distanceToSqr(hitOpt.get());
                if (distSq < bestDistSq) {
                    bestDistSq = distSq;
                    target = candidate;
                }
            }
        }

        if (target != null) {
            if (attack) {
                tryAttackEntity(player, target);
                player.swing(InteractionHand.MAIN_HAND);
                return;
            }
            if (useItem) {
                // Mount boats, horses, minecarts, etc. safely across MC 26.x signatures
                tryMountEntity(player, target);
                player.swing(InteractionHand.MAIN_HAND);
                return;
            }
        }

        BlockHitResult bhr = player.level().clip(new ClipContext(
                eyePos,
                endPos,
                ClipContext.Block.OUTLINE,
                ClipContext.Fluid.NONE,
                player
        ));
        if (bhr.getType() == HitResult.Type.BLOCK) {
            if (attack) {
                player.level().destroyBlock(bhr.getBlockPos(), true, player);
                player.swing(InteractionHand.MAIN_HAND);
            } else if (useItem) {
                tryUseItemOnBlock(player, bhr);
                player.swing(InteractionHand.MAIN_HAND);
            }
        }
    }

    private static void tryUseItemOnBlock(ServerPlayer player, BlockHitResult bhr) {
        try {
            ItemStack held = player.getMainHandItem();
            Object gm = ServerPlayer.class.getField("gameMode").get(player);
            for (var m : gm.getClass().getMethods()) {
                if ("useItemOn".equals(m.getName()) && m.getParameterCount() == 5) {
                    m.invoke(gm, player, player.level(), held, InteractionHand.MAIN_HAND, bhr);
                    return;
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private static void tryAttackEntity(ServerPlayer player, Entity target) {
        try {
            var m = player.getClass().getMethod("attack", Entity.class);
            m.invoke(player, target);
        } catch (Throwable ignored) {
        }
    }

    private static void tryMountEntity(ServerPlayer player, Entity target) {
        try {
            var m = Entity.class.getMethod("startRiding", Entity.class);
            m.invoke(player, target);
            return;
        } catch (Throwable ignored) {
        }
        try {
            var m = Entity.class.getMethod("startRiding", Entity.class, boolean.class, boolean.class);
            m.invoke(player, target, true, true);
        } catch (Throwable ignored) {
        }
    }
}
