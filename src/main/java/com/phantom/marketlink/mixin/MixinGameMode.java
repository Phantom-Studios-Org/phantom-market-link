package com.phantom.marketlink.mixin;

import com.phantom.marketlink.PhantomMarketLink;
import com.phantom.marketlink.record.BuildInputs;
//? if mc26 {
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.core.BlockPos;
//?} else {
/*import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerInteractionManager;
import net.minecraft.util.math.BlockPos;
*///?}
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// Everything the player places, breaks or moves in a container goes through here.
//? if mc26 {
@Mixin(MultiPlayerGameMode.class)
public abstract class MixinGameMode {
    @Inject(method = {"useItemOn", "useItem"}, at = @At("HEAD"))
    private void phantomMarketLink$beforePlace(CallbackInfoReturnable<?> cir) {
        phantomMarketLink$inputs().beforePlace(Minecraft.getInstance().player);
    }

    @Inject(method = {"useItemOn", "useItem"}, at = @At("RETURN"))
    private void phantomMarketLink$afterPlace(CallbackInfoReturnable<?> cir) {
        phantomMarketLink$inputs().afterPlace();
    }

    @Inject(method = "destroyBlock", at = @At("HEAD"))
    private void phantomMarketLink$beforeBreak(CallbackInfoReturnable<Boolean> cir) {
        phantomMarketLink$inputs().beforeBreak();
    }

    @Inject(method = "destroyBlock", at = @At("RETURN"))
    private void phantomMarketLink$afterBreak(BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
        phantomMarketLink$inputs().afterBreak(pos, cir.getReturnValueZ(), Minecraft.getInstance().level);
    }

    @Inject(method = "handleContainerInput", at = @At("HEAD"))
    private void phantomMarketLink$beforeSlotClick(CallbackInfo ci) {
        phantomMarketLink$inputs().beforeSlotClick(Minecraft.getInstance().player);
    }

    @Inject(method = "handleContainerInput", at = @At("RETURN"))
    private void phantomMarketLink$afterSlotClick(CallbackInfo ci) {
        Minecraft mc = Minecraft.getInstance();
        phantomMarketLink$inputs().afterSlotClick(mc.player, mc.level);
    }
//?} else {
/*@Mixin(ClientPlayerInteractionManager.class)
public abstract class MixinGameMode {
    @Inject(method = {"interactBlock", "interactItem"}, at = @At("HEAD"))
    private void phantomMarketLink$beforePlace(CallbackInfoReturnable<?> cir) {
        phantomMarketLink$inputs().beforePlace(MinecraftClient.getInstance().player);
    }

    @Inject(method = {"interactBlock", "interactItem"}, at = @At("RETURN"))
    private void phantomMarketLink$afterPlace(CallbackInfoReturnable<?> cir) {
        phantomMarketLink$inputs().afterPlace();
    }

    @Inject(method = "breakBlock", at = @At("HEAD"))
    private void phantomMarketLink$beforeBreak(CallbackInfoReturnable<Boolean> cir) {
        phantomMarketLink$inputs().beforeBreak();
    }

    @Inject(method = "breakBlock", at = @At("RETURN"))
    private void phantomMarketLink$afterBreak(BlockPos pos, CallbackInfoReturnable<Boolean> cir) {
        phantomMarketLink$inputs().afterBreak(pos, cir.getReturnValueZ(), MinecraftClient.getInstance().world);
    }

    @Inject(method = "clickSlot", at = @At("HEAD"))
    private void phantomMarketLink$beforeSlotClick(CallbackInfo ci) {
        phantomMarketLink$inputs().beforeSlotClick(MinecraftClient.getInstance().player);
    }

    @Inject(method = "clickSlot", at = @At("RETURN"))
    private void phantomMarketLink$afterSlotClick(CallbackInfo ci) {
        MinecraftClient mc = MinecraftClient.getInstance();
        phantomMarketLink$inputs().afterSlotClick(mc.player, mc.world);
    }
*///?}

    @Unique
    private static BuildInputs phantomMarketLink$inputs() {
        return PhantomMarketLink.get().buildInputs();
    }
}
