package com.phantom.marketlink.mixin;

import com.phantom.marketlink.PhantomMarketLink;
//? if mc26 {
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
//?} else {
/*import net.minecraft.block.BlockState;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.BlockPos;
*///?}
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

//? if mc26 {
@Mixin(ClientLevel.class)
//?} else {
/*@Mixin(ClientWorld.class)
*///?}
public abstract class MixinClientLevel {
    //? if mc26 {
    @Inject(method = "sendBlockUpdated", at = @At("HEAD"))
    //?} else {
    /*@Inject(method = "updateListeners", at = @At("HEAD"))
    *///?}
    private void phantomMarketLink$onBlockChange(BlockPos pos, BlockState old, BlockState state, int flags, CallbackInfo ci) {
        PhantomMarketLink.get().buildInputs().onBlockChange(pos, old, state);
    }
}
