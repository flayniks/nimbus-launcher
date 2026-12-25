package dev.flayniks.nimbus.mixin;

import dev.flayniks.nimbus.CosmeticMesh;
import dev.flayniks.nimbus.Cosmetics;
import dev.flayniks.nimbus.CosmeticsDraw;
import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//#if MC >= 11500
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
//#else
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.culling.Culler;
import net.minecraft.world.phys.Vec3;
//#endif

/** Cosmetics in the world: right after each player from 1.15, after everyone before that. */
@Mixin(LevelRenderer.class)
public abstract class LevelRendererMixin {
	@Unique private static final CosmeticMesh nimbus$mesh = new CosmeticMesh();

	//#if MC >= 11500
	@Inject(method = "renderEntity", at = @At("TAIL"), require = 0)
	private void nimbus$cosmetics(Entity entity, double camX, double camY, double camZ, float partialTick, PoseStack pose, MultiBufferSource buffers, CallbackInfo ci) {
		if (!(entity instanceof Player player)) return;
		CosmeticMesh mesh = nimbus$mesh;
		mesh.clear();
		int light = Minecraft.getInstance().getEntityRenderDispatcher().getPackedLightCoords(player, partialTick);
		Cosmetics.collect(player, camX, camY, camZ, partialTick, light, mesh);
		CosmeticsDraw.draw(pose, buffers, mesh);
	}
	//#else
	@Inject(method = "renderEntities", at = @At("TAIL"), require = 0)
	private void nimbus$cosmetics(Camera camera, Culler culler, float partialTick, CallbackInfo ci) {
		CosmeticMesh mesh = nimbus$mesh;
		mesh.clear();
		Vec3 at = camera.getPosition();
		Cosmetics.collectAll(at.x, at.y, at.z, partialTick, !camera.isDetached(), mesh);
		CosmeticsDraw.draw(mesh);
	}
	//#endif
}
