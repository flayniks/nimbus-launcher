package dev.flayniks.nimbus.mixin;

import dev.flayniks.nimbus.GuiCanvas;
import dev.flayniks.nimbus.NimbusHud;
import net.minecraft.client.gui.GuiGraphics;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Forge up to 1.20.4 (and NeoForge's first releases) draw the HUD in a class of their own instead of the game's. */
@Pseudo
@Mixin(targets = {"net.minecraftforge.client.gui.overlay.ForgeGui", "net.neoforged.neoforge.client.gui.overlay.ExtendedGui"})
public abstract class ForgeHudMixin {
	@Inject(method = "method_1753(Lnet/minecraft/class_332;F)V", at = @At("RETURN"), require = 0, remap = false)
	private void nimbus$hud(GuiGraphics graphics, float partialTick, CallbackInfo ci) {
		NimbusHud.render(new GuiCanvas(graphics));
	}
}
