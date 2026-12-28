package dev.flayniks.nimbus.mixin;

import dev.flayniks.nimbus.Clips;
import net.minecraft.client.KeyboardHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** F8 at the moment the game is told about it: a quick tap can be over before the next frame looks. */
@Mixin(KeyboardHandler.class)
public abstract class KeyMixin {
	@Inject(method = "method_1466", at = @At("HEAD"), require = 0, remap = false)
	private void nimbus$key(CallbackInfo ci) {
		Clips.tick();
	}
}
