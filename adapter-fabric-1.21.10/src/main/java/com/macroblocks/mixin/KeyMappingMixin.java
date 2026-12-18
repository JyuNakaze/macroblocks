package com.macroblocks.mixin;

import com.macroblocks.client.input.KeyMappingAccess;
import com.macroblocks.client.input.VirtualInputState;
import net.minecraft.client.KeyMapping;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(KeyMapping.class)
public abstract class KeyMappingMixin implements KeyMappingAccess {
    @Shadow
    private boolean isDown;

    @Shadow
    private int clickCount;

    @Override
    public boolean macroblocks$isRealDown() {
        return this.isDown;
    }

    @Override
    public void macroblocks$queueVirtualClick() {
        this.clickCount++;
    }

    @Inject(method = "isDown", at = @At("RETURN"), cancellable = true)
    private void macroblocks$mergeVirtualKeyDown(CallbackInfoReturnable<Boolean> cir) {
        if (!cir.getReturnValueZ()
                && VirtualInputState.getInstance().isVirtualKeyEffective((KeyMapping) (Object) this)) {
            cir.setReturnValue(true);
        }
    }
}
