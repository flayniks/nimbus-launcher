package dev.flayniks.nimbus.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import dev.flayniks.nimbus.Compat;
import dev.flayniks.nimbus.GuiCanvas;
import dev.flayniks.nimbus.MenuButtons;
import dev.flayniks.nimbus.NimbusArt;
import dev.flayniks.nimbus.NimbusLan;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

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
		if (!((PauseScreen) (Object) this).showsPauseMenu()) return;
		nimbus$shown = System.nanoTime() / 1_000_000L;
		nimbus$buttons = MenuButtons.pause(this);
		for (Button b : nimbus$buttons.widgets()) this.addWidget(b);
	}

	/** The buttons, and Nimbus LAN's "wants to join" question above the menu's blur. */
	@Inject(method = "extractRenderState", at = @At("TAIL"), require = 0)
	private void nimbus$paint(CallbackInfo ci, @Local(argsOnly = true) GuiGraphicsExtractor graphics) {
		GuiCanvas canvas = new GuiCanvas(graphics);
		if (nimbus$buttons != null) {
			NimbusArt.badgeAt(canvas, 6, 4, System.nanoTime() / 1_000_000L - nimbus$shown);
			nimbus$buttons.paint(canvas, Compat.mouseX(), Compat.mouseY());
		}
		NimbusLan.draw(canvas);
	}
}
