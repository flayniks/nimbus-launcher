package dev.flayniks.nimbus.mixin;

import dev.flayniks.nimbus.Hooks;
import net.minecraft.client.gui.screens.ConnectScreen;
//#if MC >= 11700
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
//#endif
//#if MC >= 11903
import net.minecraft.client.multiplayer.ServerData;
//#endif
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Started straight into a server, these versions connect while the game is still loading, and crash when the world
 * is there before the blocks' models are. So the connection waits for the loading screen.
 */
@Mixin(ConnectScreen.class)
public abstract class ConnectMixin {
	//#if MC >= 11903
	@Shadow
	private void connect(Minecraft game, ServerAddress address, ServerData server) {
	}

	@Inject(method = "connect", at = @At("HEAD"), cancellable = true, require = 0)
	private void nimbus$wait(Minecraft game, ServerAddress address, ServerData server, CallbackInfo ci) {
		if (Hooks.whenLoaded(() -> connect(game, address, server))) ci.cancel();
	}
	//#elif MC >= 11700
	@Shadow
	private void connect(Minecraft game, ServerAddress address) {
	}

	@Inject(method = "connect", at = @At("HEAD"), cancellable = true, require = 0)
	private void nimbus$wait(Minecraft game, ServerAddress address, CallbackInfo ci) {
		if (Hooks.whenLoaded(() -> connect(game, address))) ci.cancel();
	}
	//#else
	@Shadow
	private void connect(String host, int port) {
	}

	@Inject(method = "connect", at = @At("HEAD"), cancellable = true, require = 0)
	private void nimbus$wait(String host, int port, CallbackInfo ci) {
		if (Hooks.whenLoaded(() -> connect(host, port))) ci.cancel();
	}
	//#endif
}
