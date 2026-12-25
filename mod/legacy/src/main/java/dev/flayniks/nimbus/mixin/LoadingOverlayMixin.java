package dev.flayniks.nimbus.mixin;

import dev.flayniks.nimbus.GuiCanvas;
import dev.flayniks.nimbus.Hooks;
import dev.flayniks.nimbus.NimbusArt;
import net.minecraft.Util;
import net.minecraft.client.gui.screens.LoadingOverlay;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//#if MC >= 11600
import com.mojang.blaze3d.vertex.PoseStack;
//#endif
//#if MC >= 11700
import java.util.function.IntSupplier;
//#endif

/**
 * Swaps the Mojang loading screen for the Nimbus one. Vanilla keeps running its own logic (fades,
 * finishing the reload, closing the overlay); we only recolour its background, hide its logo and
 * bar, and draw ours on top.
 */
@Mixin(value = LoadingOverlay.class, priority = 900)
public abstract class LoadingOverlayMixin {
	@Shadow @Final private boolean fadeIn;
	@Shadow private float currentProgress;
	@Shadow private long fadeOutStart;
	@Shadow private long fadeInStart;

	@Unique private long nimbus$born = -1L;

	//#if MC >= 11600
	@ModifyArg(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/LoadingOverlay;fill(Lcom/mojang/blaze3d/vertex/PoseStack;IIIII)V"), index = 5, require = 0)
	//#else
	@ModifyArg(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/LoadingOverlay;fill(IIIII)V"), index = 4, require = 0)
	//#endif
	private int nimbus$background(int argb) {
		return NimbusArt.LOADING ? argb & 0xFF000000 | NimbusArt.BG : argb;
	}

	//#if MC >= 11700
	/** The clear colour comes from here. */
	@Redirect(method = "render", at = @At(value = "INVOKE", target = "Ljava/util/function/IntSupplier;getAsInt()I"), require = 0)
	private int nimbus$clear(IntSupplier color) {
		return NimbusArt.LOADING ? 0xFF000000 | NimbusArt.BG : color.getAsInt();
	}
	//#endif

	//#if MC >= 11600
	@Redirect(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/LoadingOverlay;blit(Lcom/mojang/blaze3d/vertex/PoseStack;IIIIFFIIII)V"), require = 0)
	private void nimbus$logo(PoseStack pose, int x, int y, int w, int h, float u, float v, int uw, int vh, int tw, int th) {
		if (!NimbusArt.LOADING) net.minecraft.client.gui.GuiComponent.blit(pose, x, y, w, h, u, v, uw, vh, tw, th);
	}

	@Inject(method = "drawProgressBar", at = @At("HEAD"), cancellable = true, require = 0)
	private void nimbus$hideBar(PoseStack pose, int x1, int y1, int x2, int y2, float alpha, CallbackInfo ci) {
		if (NimbusArt.LOADING) ci.cancel();
	}

	@Inject(method = "render", at = @At("TAIL"), require = 0)
	private void nimbus$draw(PoseStack pose, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
	//#else
	@Redirect(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/LoadingOverlay;blit(IIIIII)V"), require = 0)
	private void nimbus$logo(LoadingOverlay self, int x, int y, int u, int v, int w, int h) {
		if (!NimbusArt.LOADING) self.blit(x, y, u, v, w, h);
	}

	//#if MC >= 11500
	@Inject(method = "drawProgressBar", at = @At("HEAD"), cancellable = true, require = 0)
	private void nimbus$hideBar(int x1, int y1, int x2, int y2, float alpha, CallbackInfo ci) {
	//#else
	@Inject(method = "drawProgressBar", at = @At("HEAD"), cancellable = true, require = 0)
	private void nimbus$hideBar(int x1, int y1, int x2, int y2, float progress, float alpha, CallbackInfo ci) {
	//#endif
		if (NimbusArt.LOADING) ci.cancel();
	}

	@Inject(method = "render", at = @At("TAIL"), require = 0)
	private void nimbus$draw(int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
	//#endif
		// Settings → Animations → "Nimbus loading screen" off: leave Mojang's screen alone
		if (!NimbusArt.LOADING) return;
		long now = Util.getMillis();
		if (nimbus$born < 0) nimbus$born = fadeIn ? now : Hooks.begun(now);
		float out = fadeOutStart > -1L ? (now - fadeOutStart) / 1000f : -1f;
		float in = fadeInStart > -1L ? (now - fadeInStart) / 500f : -1f;
		float alpha;
		boolean opaque;
		if (out >= 1f) {
			alpha = 1f - NimbusArt.clamp01(out - 1f);
			opaque = false;
		} else if (fadeIn) {
			alpha = NimbusArt.clamp01(in);
			opaque = in >= 1f;
		} else {
			alpha = 1f;
			opaque = true;
		}
		float bar = out < 0f ? 1f : 1f - NimbusArt.clamp01(out);
		GuiCanvas canvas = new GuiCanvas();
		NimbusArt.loading(canvas, currentProgress, alpha, bar, opaque, now - nimbus$born, fadeIn);
		canvas.done();
	}
}
