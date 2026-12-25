package dev.flayniks.nimbus.mixin;

import dev.flayniks.nimbus.Cosmetics;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The inventory's picture of you shows your own skin, not your player model. */
@Mixin(InventoryScreen.class)
public abstract class InventoryScreenMixin {
	//#if MC >= 11500
	@Inject(method = "renderEntityInInventory", at = @At("HEAD"), require = 0)
	//#else
	@Inject(method = "renderPlayerModel", at = @At("HEAD"), require = 0)
	//#endif
	private static void nimbus$dollIn(CallbackInfo ci) {
		Cosmetics.doll++;
	}

	//#if MC >= 11500
	@Inject(method = "renderEntityInInventory", at = @At("RETURN"), require = 0)
	//#else
	@Inject(method = "renderPlayerModel", at = @At("RETURN"), require = 0)
	//#endif
	private static void nimbus$dollOut(CallbackInfo ci) {
		Cosmetics.doll = Math.max(0, Cosmetics.doll - 1);
	}
}
