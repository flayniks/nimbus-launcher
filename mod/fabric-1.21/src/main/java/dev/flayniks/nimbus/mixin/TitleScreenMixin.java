package dev.flayniks.nimbus.mixin;

import dev.flayniks.nimbus.GuiCanvas;
import dev.flayniks.nimbus.MenuBackground;
import dev.flayniks.nimbus.MenuButtons;
import dev.flayniks.nimbus.NimbusArt;
import net.minecraft.client.gui.GuiGraphics;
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

	@Inject(method = "render", at = @At("TAIL"), require = 0)
	private void nimbus$badge(GuiGraphics graphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
		long now = System.nanoTime() / 1_000_000L;
		if (nimbus$shown < 0) nimbus$shown = now;
		GuiCanvas canvas = new GuiCanvas(graphics);
		NimbusArt.badge(canvas, now - nimbus$shown);
		if (nimbus$buttons != null) nimbus$buttons.paint(canvas, mouseX, mouseY);
	}

	/** 1.20 – 1.20.4 draw the panorama here, before the logo and buttons: paint the menu background over it. */
	@Inject(method = "method_25394(Lnet/minecraft/class_332;IIF)V", at = @At(value = "INVOKE", target = "Lnet/minecraft/class_766;method_3317(FF)V", shift = At.Shift.AFTER), require = 0, remap = false)
	private void nimbus$legacyBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
		MenuBackground.draw(new GuiCanvas(graphics));
	}
}
