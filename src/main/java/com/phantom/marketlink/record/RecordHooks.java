package com.phantom.marketlink.record;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.event.player.AttackBlockCallback;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
//? if mc26 {
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
//?} else {
/*import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
*///?}

// Game events for ReplayRecorder, so the vanilla names stay in one file.
public final class RecordHooks {

    private RecordHooks() {
    }

    public static void register(ReplayRecorder recorder) {
        //? if mc26 {
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            if (isLocal(player) && hand == InteractionHand.MAIN_HAND) {
                var pos = hit.getBlockPos();
                recorder.onUse(pos.getX(), pos.getY(), pos.getZ(), asEmptyHand(player), level.getGameTime());
            }
            return InteractionResult.PASS;
        });
        // creative would break the build
        AttackBlockCallback.EVENT.register((player, level, hand, pos, direction) -> {
            if (isLocal(player) && recorder.onHit(pos.getX(), pos.getY(), pos.getZ(), player.isCreative(),
                    level.getGameTime()) && player.isCreative()) {
                return InteractionResult.FAIL;
            }
            return InteractionResult.PASS;
        });
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.player == null || client.level == null) {
                recorder.onDisconnect();
                return;
            }
            var at = client.player.blockPosition();
            recorder.onTick(at.getX(), at.getY(), at.getZ(), client.level.getGameTime(),
                    client.options.keyAttack.isDown());
        });
        //?} else {
        /*UseBlockCallback.EVENT.register((player, world, hand, hit) -> {
            if (isLocal(player) && hand == Hand.MAIN_HAND) {
                var pos = hit.getBlockPos();
                recorder.onUse(pos.getX(), pos.getY(), pos.getZ(), asEmptyHand(player), world.getTime());
            }
            return ActionResult.PASS;
        });
        // creative would break the build
        AttackBlockCallback.EVENT.register((player, world, hand, pos, direction) -> {
            if (isLocal(player) && recorder.onHit(pos.getX(), pos.getY(), pos.getZ(), player.isCreative(),
                    world.getTime()) && player.isCreative()) {
                return ActionResult.FAIL;
            }
            return ActionResult.PASS;
        });
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.player == null || client.world == null) {
                recorder.onDisconnect();
                return;
            }
            var at = client.player.getBlockPos();
            recorder.onTick(at.getX(), at.getY(), at.getZ(), client.world.getTime(),
                    client.options.attackKey.isPressed());
        });
        *///?}
    }

    // in singleplayer the integrated server fires these too, for its own copy of the player
    //? if mc26 {
    private static boolean isLocal(Player player) {
        return player == Minecraft.getInstance().player;
    }

    // vanilla skips the block when sneaking with anything in hand
    private static boolean asEmptyHand(Player player) {
        return player.getMainHandItem().isEmpty()
                && (!player.isSecondaryUseActive() || player.getOffhandItem().isEmpty());
    }
    //?} else {
    /*private static boolean isLocal(PlayerEntity player) {
        return player == MinecraftClient.getInstance().player;
    }

    private static boolean asEmptyHand(PlayerEntity player) {
        return player.getMainHandStack().isEmpty()
                && (!player.shouldCancelInteraction() || player.getOffHandStack().isEmpty());
    }
    *///?}
}
