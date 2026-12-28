package dev.flayniks.nimbus.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import dev.flayniks.nimbus.Clips;
import dev.flayniks.nimbus.Compat;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.input.KeyEvent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** F8 at the moment the game is told about it: a quick tap can be over before the next frame looks. */
@Mixin(KeyboardHandler.class)
public abstract class KeyMixin {
	@Inject(method = "keyPress", at = @At("HEAD"), require = 0)
	private void nimbus$key(CallbackInfo ci, @Local(argsOnly = true) int action, @Local(argsOnly = true) KeyEvent event) {
		if (Compat.isF8(event.key())) Clips.key(action != 0);
	}
}
