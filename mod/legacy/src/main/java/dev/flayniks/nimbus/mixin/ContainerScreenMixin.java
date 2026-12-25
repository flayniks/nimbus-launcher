package dev.flayniks.nimbus.mixin;

import dev.flayniks.nimbus.GuiCanvas;
import dev.flayniks.nimbus.NimbusArt;
import dev.flayniks.nimbus.NimbusConfig;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//#if MC >= 11600
import com.mojang.blaze3d.vertex.PoseStack;
//#endif

/** The Nimbus badge in the bottom-left corner while your inventory is open. */
@Mixin(AbstractContainerScreen.class)
public abstract class ContainerScreenMixin {
	@Unique private long nimbus$opened = -1L;

	@Inject(method = "render", at = @At("TAIL"), require = 0)
	//#if MC >= 11600
	private void nimbus$watermark(PoseStack pose, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
	//#else
	private void nimbus$watermark(int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
	//#endif
		Object self = this;
		if (!(self instanceof InventoryScreen) && !(self instanceof CreativeModeInventoryScreen)) return;
		if (!NimbusConfig.on("inventory.watermark", true)) return;
		long now = System.nanoTime() / 1_000_000L;
		if (nimbus$opened < 0) nimbus$opened = now;
		GuiCanvas canvas = new GuiCanvas();
		NimbusArt.watermark(canvas, now - nimbus$opened);
		canvas.done();
	}
}
