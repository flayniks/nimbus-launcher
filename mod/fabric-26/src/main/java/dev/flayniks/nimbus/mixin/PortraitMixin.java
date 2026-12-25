package dev.flayniks.nimbus.mixin;

import dev.flayniks.nimbus.Cosmetics;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** InventoryScreenMixin from 26.4 on, where the picture of you is a widget of its own. */
@Mixin(targets = "net.minecraft.client.gui.screens.social.EntityPortraitWidget")
public abstract class PortraitMixin {
	@Inject(method = "extractRenderState(Lnet/minecraft/world/entity/Entity;)Lnet/minecraft/client/renderer/entity/state/EntityRenderState;", at = @At("HEAD"), require = 0)
	private static void nimbus$dollIn(CallbackInfoReturnable<?> cir) {
		Cosmetics.doll++;
	}

	@Inject(method = "extractRenderState(Lnet/minecraft/world/entity/Entity;)Lnet/minecraft/client/renderer/entity/state/EntityRenderState;", at = @At("RETURN"), require = 0)
	private static void nimbus$dollOut(CallbackInfoReturnable<?> cir) {
		Cosmetics.doll = Math.max(0, Cosmetics.doll - 1);
	}
}
