//#if MC < 11700
package dev.flayniks.nimbus.mixin;

import dev.flayniks.nimbus.Hooks;
import dev.flayniks.nimbus.NimbusArt;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
//#if MC < 11500
import org.spongepowered.asm.mixin.injection.ModifyArg;
//#endif
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Forge up to 1.16.5 builds its mods before the game's loading screen exists, with a white screen of its own
 * meanwhile, and writes its messages over the loading screen after that. The Nimbus one goes over both.
 */
@Pseudo
@Mixin(targets = "net.minecraftforge.fml.client.EarlyLoaderGUI", remap = false)
public abstract class ForgeLoadingMixin {
	@Unique private boolean nimbus$early;

	//#if MC < 11500
	// its very first picture is a white window
	@ModifyArg(method = "<init>", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/platform/GlStateManager;clearColor(FFFF)V"), index = 0, remap = false, require = 0)
	private float nimbus$red(float white) {
		return NimbusArt.LOADING ? (NimbusArt.BG >> 16 & 255) / 255f : white;
	}

	@ModifyArg(method = "<init>", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/platform/GlStateManager;clearColor(FFFF)V"), index = 1, remap = false, require = 0)
	private float nimbus$green(float white) {
		return NimbusArt.LOADING ? (NimbusArt.BG >> 8 & 255) / 255f : white;
	}

	@ModifyArg(method = "<init>", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/platform/GlStateManager;clearColor(FFFF)V"), index = 2, remap = false, require = 0)
	private float nimbus$blue(float white) {
		return NimbusArt.LOADING ? (NimbusArt.BG & 255) / 255f : white;
	}
	//#endif

	@Inject(method = "renderTick", at = @At("HEAD"), remap = false, require = 0)
	private void nimbus$tick(CallbackInfo ci) {
		nimbus$early = true;
	}

	@Inject(method = "renderTick", at = @At("RETURN"), remap = false, require = 0)
	private void nimbus$ticked(CallbackInfo ci) {
		nimbus$early = false;
	}

	@Inject(method = "renderBackground", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
	private void nimbus$noRed(CallbackInfo ci) {
		if (NimbusArt.LOADING) ci.cancel();
	}

	@Inject(method = "renderMessages", at = @At("HEAD"), cancellable = true, remap = false, require = 0)
	private void nimbus$draw(CallbackInfo ci) {
		if (!NimbusArt.LOADING) return;
		if (nimbus$early) Hooks.forgeLoading();
		ci.cancel();
	}
}
//#endif
