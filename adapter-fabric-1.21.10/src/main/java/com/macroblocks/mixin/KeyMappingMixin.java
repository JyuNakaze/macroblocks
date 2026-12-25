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
        KeyMapping self = (KeyMapping) (Object) this;
        VirtualInputState state = VirtualInputState.getInstance();
        if (state.isMappingSuppressed(self)) {
            cir.setReturnValue(false);
            return;
        }
        if (!cir.getReturnValueZ() && state.isVirtualKeyEffective(self)) {
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "consumeClick", at = @At("HEAD"), cancellable = true)
    private void macroblocks$suppressConflictingClick(CallbackInfoReturnable<Boolean> cir) {
        KeyMapping self = (KeyMapping) (Object) this;
        if (VirtualInputState.getInstance().isMappingSuppressed(self)) {
            this.clickCount = 0;
            cir.setReturnValue(false);
        }
    }
}
