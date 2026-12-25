package dev.flayniks.nimbus.mixin;

import dev.flayniks.nimbus.GuiCanvas;
import dev.flayniks.nimbus.MenuBackground;
import net.minecraft.client.renderer.PanoramaRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Menu background: the Nimbus landscape or your picture instead of the spinning panorama. */
@Mixin(PanoramaRenderer.class)
public abstract class PanoramaMixin {
	@Inject(method = "render", at = @At("HEAD"), cancellable = true, require = 0)
	private void nimbus$background(float partialTick, float alpha, CallbackInfo ci) {
		GuiCanvas canvas = new GuiCanvas();
		if (MenuBackground.draw(canvas)) ci.cancel();
		canvas.done();
	}
}
