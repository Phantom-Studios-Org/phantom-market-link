package com.phantom.marketlink.mixin;

import com.phantom.marketlink.PhantomMarketLink;
//? if mc26 {
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundTakeItemEntityPacket;
//?} else {
/*import net.minecraft.client.network.ClientPlayNetworkHandler;
import net.minecraft.network.packet.s2c.play.ItemPickupAnimationS2CPacket;
*///?}
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

// At RETURN: the first call comes from the network thread and throws to move to the client one.
//? if mc26 {
@Mixin(ClientPacketListener.class)
//?} else {
/*@Mixin(ClientPlayNetworkHandler.class)
*///?}
public abstract class MixinClientPacketListener {
    //? if mc26 {
    @Inject(method = "handleTakeItemEntity", at = @At("RETURN"))
    private void phantomMarketLink$onPickup(ClientboundTakeItemEntityPacket packet, CallbackInfo ci) {
    //?} else {
    /*@Inject(method = "onItemPickupAnimation", at = @At("RETURN"))
    private void phantomMarketLink$onPickup(ItemPickupAnimationS2CPacket packet, CallbackInfo ci) {
    *///?}
        //? if mc264 {
        /*int item = packet.itemId();
        *///?} elif mc26 {
        int item = packet.getItemId();
        //?} else {
        /*int item = packet.getEntityId();
        *///?}
        PhantomMarketLink.get().buildInputs().onPickup(item);
    }
}
