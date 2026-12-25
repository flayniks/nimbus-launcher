package dev.flayniks.nimbus.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import dev.flayniks.nimbus.Compat;
import dev.flayniks.nimbus.GuiCanvas;
import dev.flayniks.nimbus.MenuButtons;
import dev.flayniks.nimbus.NimbusArt;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The Nimbus badge in the top-left corner, with the Nimbus Menu and Skins & Capes buttons under it. */
@Mixin(TitleScreen.class)
public abstract class TitleScreenMixin extends Screen {
	@Unique private long nimbus$shown = -1L;
	@Unique private MenuButtons nimbus$buttons;

	protected TitleScreenMixin(Component title) {
		super(title);
	}

	@Inject(method = "init", at = @At("TAIL"), require = 0)
	private void nimbus$addButtons(CallbackInfo ci) {
		nimbus$buttons = MenuButtons.title(this);
		for (Button b : nimbus$buttons.widgets()) this.addWidget(b);
	}

	@Inject(method = "extractRenderState", at = @At("TAIL"), require = 0)
	private void nimbus$badge(CallbackInfo ci, @Local(argsOnly = true) GuiGraphicsExtractor graphics) {
		long now = System.nanoTime() / 1_000_000L;
		if (nimbus$shown < 0) nimbus$shown = now;
		GuiCanvas canvas = new GuiCanvas(graphics);
		NimbusArt.badge(canvas, now - nimbus$shown);
		if (nimbus$buttons != null) nimbus$buttons.paint(canvas, Compat.mouseX(), Compat.mouseY());
	}
}
