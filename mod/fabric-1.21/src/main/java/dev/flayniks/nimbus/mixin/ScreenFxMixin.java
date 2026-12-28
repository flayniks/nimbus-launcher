package dev.flayniks.nimbus.mixin;

import dev.flayniks.nimbus.CrazyFx;
import dev.flayniks.nimbus.GuiCanvas;
import dev.flayniks.nimbus.NimbusHud;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Crazy animations and Nimbus' own notices over every menu. renderWithTooltip is the one call every screen is drawn
 * through (renamed renderWithTooltipAndSubtitles in 1.21.6, same intermediary name).
 */
@Mixin(Screen.class)
public abstract class ScreenFxMixin {
	@Inject(method = "renderWithTooltip", at = @At("HEAD"), require = 0)
	private void nimbus$fxBefore(GuiGraphics graphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
		CrazyFx.beforeScreen(new GuiCanvas(graphics), (Screen) (Object) this);
	}

	@Inject(method = "renderWithTooltip", at = @At("TAIL"), require = 0)
	private void nimbus$fx(GuiGraphics graphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
		GuiCanvas canvas = new GuiCanvas(graphics);
		CrazyFx.afterScreen(canvas, (Screen) (Object) this, mouseX, mouseY);
		NimbusHud.overMenu(canvas);
	}
}
