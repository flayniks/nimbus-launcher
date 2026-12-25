package dev.flayniks.nimbus.mixin;

import dev.flayniks.nimbus.GuiCanvas;
import dev.flayniks.nimbus.NimbusHud;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Draws the Nimbus HUD on top of vanilla's (at every return: Forge leaves early to draw its own). The HUD lives in Hud from 26.2 on, in Gui before. */
@Mixin(targets = {"net.minecraft.client.gui.Hud", "net.minecraft.client.gui.Gui"})
public abstract class HudMixin {
	@Inject(method = "extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;Lnet/minecraft/client/DeltaTracker;)V", at = @At("RETURN"), require = 0)
	private void nimbus$hud(GuiGraphicsExtractor graphics, DeltaTracker delta, CallbackInfo ci) {
		NimbusHud.render(new GuiCanvas(graphics));
	}

	/** 26.4 on */
	@Inject(method = "extractRenderState(Lnet/minecraft/client/gui/GuiGraphicsExtractor;)V", at = @At("RETURN"), require = 0)
	private void nimbus$hudToo(GuiGraphicsExtractor graphics, CallbackInfo ci) {
		NimbusHud.render(new GuiCanvas(graphics));
	}
}
