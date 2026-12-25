package com.macroblocks.mixin;

import net.minecraft.client.MouseHandler;
import net.minecraft.client.input.MouseButtonInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(MouseHandler.class)
public interface MouseHandlerInvoker {
    @Invoker("onButton")
    void macroblocks$invokeOnButton(long windowPointer, MouseButtonInfo buttonInfo, int action);

    @Invoker("onScroll")
    void macroblocks$invokeOnScroll(long windowPointer, double xOffset, double yOffset);

    @Invoker("onMove")
    void macroblocks$invokeOnMove(long windowPointer, double x, double y);
}
