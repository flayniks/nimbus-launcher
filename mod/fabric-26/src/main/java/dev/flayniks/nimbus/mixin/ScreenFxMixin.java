package dev.flayniks.nimbus.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import dev.flayniks.nimbus.Compat;
import dev.flayniks.nimbus.CrazyFx;
import dev.flayniks.nimbus.GameStatus;
import dev.flayniks.nimbus.NimbusLan;
import dev.flayniks.nimbus.GuiCanvas;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Crazy animations over every menu (and the Discord status check), hooked on the call every screen is drawn through. */
@Mixin(Screen.class)
public abstract class ScreenFxMixin {
	@Inject(method = "extractRenderStateWithTooltipAndSubtitles", at = @At("HEAD"), require = 0)
	private void nimbus$fxBefore(CallbackInfo ci, @Local(argsOnly = true) GuiGraphicsExtractor graphics) {
		CrazyFx.beforeScreen(new GuiCanvas(graphics), (Screen) (Object) this);
	}

	@Inject(method = "extractRenderStateWithTooltipAndSubtitles", at = @At("TAIL"), require = 0)
	private void nimbus$fx(CallbackInfo ci, @Local(argsOnly = true) GuiGraphicsExtractor graphics) {
		NimbusLan.watch();
		GameStatus.frame();
		CrazyFx.afterScreen(new GuiCanvas(graphics), (Screen) (Object) this, Compat.mouseX(), Compat.mouseY());
	}
}
