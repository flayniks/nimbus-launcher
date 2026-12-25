package dev.flayniks.nimbus.mixin;

import dev.flayniks.nimbus.Hooks;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The one place every frame's HUD and menu are drawn from: Nimbus' HUD goes on top of the game's, and the
 * crazy animations go around the open menu. Forge draws menus through a method of its own.
 */
@Mixin(GameRenderer.class)
public abstract class GameRendererMixin {
	//#if MC >= 11600
	@Inject(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/Gui;render(Lcom/mojang/blaze3d/vertex/PoseStack;F)V", shift = At.Shift.AFTER), require = 0)
	//#else
	@Inject(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/Gui;render(F)V", shift = At.Shift.AFTER), require = 0)
	//#endif
	private void nimbus$hud(float partialTick, long time, boolean world, CallbackInfo ci) {
		Hooks.hud();
	}

	//#if MC >= 11904
	@Inject(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/Screen;renderWithTooltip(Lcom/mojang/blaze3d/vertex/PoseStack;IIF)V"), require = 0)
	//#elif MC >= 11600
	@Inject(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/Screen;render(Lcom/mojang/blaze3d/vertex/PoseStack;IIF)V"), require = 0)
	//#else
	@Inject(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/Screen;render(IIF)V"), require = 0)
	//#endif
	private void nimbus$before(float partialTick, long time, boolean world, CallbackInfo ci) {
		Hooks.beforeScreen();
	}

	//#if MC >= 11904
	@Inject(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/Screen;renderWithTooltip(Lcom/mojang/blaze3d/vertex/PoseStack;IIF)V", shift = At.Shift.AFTER), require = 0)
	//#elif MC >= 11600
	@Inject(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/Screen;render(Lcom/mojang/blaze3d/vertex/PoseStack;IIF)V", shift = At.Shift.AFTER), require = 0)
	//#else
	@Inject(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/screens/Screen;render(IIF)V", shift = At.Shift.AFTER), require = 0)
	//#endif
	private void nimbus$after(float partialTick, long time, boolean world, CallbackInfo ci) {
		Hooks.afterScreen();
	}

	@Inject(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraftforge/client/ForgeHooksClient;drawScreen", remap = false), require = 0)
	private void nimbus$beforeForge(float partialTick, long time, boolean world, CallbackInfo ci) {
		Hooks.beforeScreen();
	}

	@Inject(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraftforge/client/ForgeHooksClient;drawScreen", remap = false, shift = At.Shift.AFTER), require = 0)
	private void nimbus$afterForge(float partialTick, long time, boolean world, CallbackInfo ci) {
		Hooks.afterScreen();
	}
}
