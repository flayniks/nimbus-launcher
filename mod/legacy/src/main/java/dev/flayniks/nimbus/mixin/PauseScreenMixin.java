package dev.flayniks.nimbus.mixin;

import dev.flayniks.nimbus.GuiCanvas;
import dev.flayniks.nimbus.MenuButtons;
import dev.flayniks.nimbus.NimbusArt;
import dev.flayniks.nimbus.NimbusLan;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//#if MC >= 11600
import com.mojang.blaze3d.vertex.PoseStack;
//#endif

/** The Nimbus badge and buttons down the pause menu's left side (toasts cover the right). */
@Mixin(PauseScreen.class)
public abstract class PauseScreenMixin extends Screen {
	@Unique private MenuButtons nimbus$buttons;
	@Unique private long nimbus$shown;

	protected PauseScreenMixin(Component title) {
		super(title);
	}

	@Inject(method = "init", at = @At("TAIL"), require = 0)
	private void nimbus$addButtons(CallbackInfo ci) {
		// F3+Esc pauses without a menu: leave that screen empty
		if (this.children().isEmpty()) return;
		nimbus$shown = System.nanoTime() / 1_000_000L;
		nimbus$buttons = MenuButtons.pause(this).on(this);
	}

	/** The buttons, and Nimbus LAN's "wants to join" question. */
	@Inject(method = "render", at = @At("TAIL"), require = 0)
	//#if MC >= 11600
	private void nimbus$paint(PoseStack pose, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
	//#else
	private void nimbus$paint(int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
	//#endif
		GuiCanvas canvas = new GuiCanvas();
		if (nimbus$buttons != null) {
			NimbusArt.badgeAt(canvas, 6, 4, System.nanoTime() / 1_000_000L - nimbus$shown);
			nimbus$buttons.paint(canvas, mouseX, mouseY);
		}
		NimbusLan.draw(canvas);
		canvas.done();
	}
}
