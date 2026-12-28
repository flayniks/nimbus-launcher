package dev.flayniks.nimbus;

import dev.flayniks.nimbus.mixin.OptionAccess;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.Options;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/** Minecraft 1.20 and later, as Nimbus sees it. What changed between those versions is in Compat, one for 1.20-1.21.11 and one for 26.x. */
public final class GameImpl extends Game {
	private static Minecraft mc() {
		return Minecraft.getInstance();
	}

	// ------------------------------------------------------------------ the program

	@Override
	public Path dir() {
		return mc().gameDirectory.toPath();
	}

	@Override
	public String token() {
		return mc().getUser().getAccessToken();
	}

	@Override
	public long millis() {
		return Compat.millis();
	}

	@Override
	public void later(Runnable r) {
		mc().execute(r);
	}

	@Override
	public boolean keyDown(int key) {
		return Compat.keyDown(key);
	}

	@Override
	public boolean mouseDown(boolean left) {
		return Compat.mouseDown(left);
	}

	@Override
	public boolean focused() {
		return mc().isWindowActive();
	}

	@Override
	public int fps() {
		return mc().getFps();
	}

	@Override
	public int[] framebuffer() {
		return Compat.framebuffer();
	}

	// ------------------------------------------------------------------ screens

	@Override
	public Object screen() {
		return Compat.screen();
	}

	@Override
	public void show(Object screen) {
		Compat.setScreen((Screen) screen);
	}

	@Override
	public Object host(Page page) {
		return new PageScreen(page);
	}

	@Override
	public Page page(Object screen) {
		return screen instanceof PageHost h ? h.page : null;
	}

	@Override
	public Kind kind(Object screen) {
		return screen instanceof ChatScreen ? Kind.CHAT : screen instanceof PauseScreen ? Kind.PAUSE : screen instanceof AbstractContainerScreen<?> ? Kind.CONTAINER : Kind.OTHER;
	}

	@Override
	public boolean hudHidden() {
		return Compat.hudHidden();
	}

	@Override
	public int[] widgetAt(Object screen, int mx, int my) {
		if (!(screen instanceof Screen s)) return null;
		AbstractWidget w = hovered(s.children(), mx, my, 0);
		return w == null ? null : new int[] {w.getX(), w.getY(), w.getWidth(), w.getHeight()};
	}

	/** The smallest button-sized widget under the mouse, looking inside lists too. */
	private static AbstractWidget hovered(List<? extends GuiEventListener> children, int mx, int my, int depth) {
		AbstractWidget best = null;
		for (GuiEventListener l : children) {
			AbstractWidget found = null;
			if (l instanceof AbstractWidget w && Compat.shown(w) && mx >= w.getX() && my >= w.getY() && mx < w.getX() + w.getWidth() && my < w.getY() + w.getHeight()) {
				if (w.getHeight() <= 40 && w.getWidth() <= 420) found = w;
			}
			if (found == null && depth < 3 && l instanceof ContainerEventHandler box) {
				try {
					found = hovered(box.children(), mx, my, depth + 1);
				} catch (Throwable ignored) {
					// not a list we can look into
				}
			}
			if (found != null && (best == null || found.getWidth() * found.getHeight() < best.getWidth() * best.getHeight())) best = found;
		}
		return best;
	}

	// ------------------------------------------------------------------ pictures

	@Override
	public Object makeTexture(byte[] png, String name) throws IOException {
		return Compat.makeTexture(png, name);
	}

	@Override
	public void releaseTexture(Object id) {
		Compat.releaseTexture(id);
	}

	@Override
	public Object makePicture(int w, int h, String name) throws IOException {
		return Compat.makePicture(w, h, name);
	}

	@Override
	public void paintPicture(Object id, int w, int h, byte[] rgba) throws IOException {
		Compat.paintPicture(id, w, h, rgba);
	}

	@Override
	public void pickPng(Consumer<String> done) {
		Compat.pickPng(done);
	}

	@Override
	public void pickSkins(Consumer<List<Path>> done, Runnable fallback) {
		Compat.pickSkins(done, fallback);
	}

	// ------------------------------------------------------------------ the world

	@Override
	public Object world() {
		return mc().level;
	}

	@Override
	public Object self() {
		return mc().player;
	}

	@Override
	public Me me() {
		Minecraft mc = mc();
		LocalPlayer p = mc.player;
		if (p == null || mc.level == null) return null;
		Me m = new Me();
		m.x = p.getX();
		m.y = p.getY();
		m.z = p.getZ();
		m.yaw = p.getYRot();
		m.vy = p.getDeltaMovement().y;
		m.health = p.getHealth();
		m.alive = p.isAlive();
		m.food = p.getFoodData().getFoodLevel();
		m.xp = p.totalExperience;
		m.level = p.experienceLevel;
		m.progress = p.experienceProgress;
		m.slot = Compat.selectedSlot(p);
		m.dimension = String.valueOf(mc.level.dimension());
		m.peaceful = mc.level.getDifficulty() == Difficulty.PEACEFUL;
		m.paused = mc.isPaused();
		m.players = mc.level.players().size();
		m.creative = p.getAbilities().instabuild;
		m.spectator = p.isSpectator();
		m.flying = p.getAbilities().flying;
		m.riding = p.isPassenger();
		m.gliding = p.isFallFlying();
		m.water = p.isSwimming() || p.isInWater();
		m.climbing = p.onClimbable();
		m.ground = p.onGround();
		m.sprinting = p.isSprinting();
		m.sleeping = p.isSleeping();
		m.usingItem = p.isUsingItem();
		m.fishing = p.fishing != null;
		return m;
	}

	@Override
	public Collection<?> players() {
		return mc().level == null ? Collections.emptyList() : mc().level.players();
	}

	@Override
	public boolean isPlayer(Object entity) {
		return entity instanceof Player;
	}

	@Override
	public UUID uuid(Object player) {
		return ((Player) player).getUUID();
	}

	@Override
	public String name(Object player) {
		return ((Player) player).getName().getString();
	}

	@Override
	public boolean unseen(Object player) {
		return ((Player) player).isInvisible() || ((Player) player).isSpectator();
	}

	@Override
	public Avatar avatar(Object player, float pt) {
		Player p = (Player) player;
		Avatar a = new Avatar();
		a.x = p.getX();
		a.y = p.getY();
		a.z = p.getZ();
		a.xo = p.xo;
		a.yo = p.yo;
		a.zo = p.zo;
		a.bodyYaw = p.yBodyRot;
		a.bodyYawO = p.yBodyRotO;
		a.headYaw = p.yHeadRot;
		a.headYawO = p.yHeadRotO;
		a.pitch = p.getXRot();
		a.pitchO = p.xRotO;
		a.attack = Compat.attackAnim(p, pt);
		a.walk = p.walkAnimation.position(pt);
		a.walkSpeed = p.walkAnimation.speed(pt);
		a.crouch = p.isCrouching();
		String pose = p.getPose().name();
		a.swim = pose.equals("SWIMMING");
		a.glide = pose.equals("FALL_FLYING");
		a.spin = pose.equals("SPIN_ATTACK");
		a.sleep = pose.equals("SLEEPING");
		a.sit = p.isPassenger();
		a.climb = p.onClimbable();
		a.ground = p.onGround();
		a.water = p.isInWater();
		a.hurt = p.hurtTime > 0;
		if (a.sleep) {
			Direction bed = p.getBedOrientation();
			if (bed != null) {
				a.bed = true;
				a.bedX = bed.getStepX();
				a.bedZ = bed.getStepZ();
			}
		}
		return a;
	}

	@Override
	public int skinLayers(Object player) {
		return Compat.modelParts((Player) player);
	}

	@Override
	public void sendSkinLayers() {
		mc().options.broadcastOptions();
	}

	@Override
	public int light(Object player, float pt) {
		try {
			return mc().getEntityRenderDispatcher().getPackedLightCoords((Player) player, pt);
		} catch (Throwable t) {
			return CosmeticMesh.FULL_BRIGHT;
		}
	}

	@Override
	public boolean living(Object entity) {
		return entity instanceof LivingEntity;
	}

	@Override
	public boolean dead(Object entity) {
		return entity instanceof LivingEntity l && l.isDeadOrDying();
	}

	@Override
	public boolean gone(Object entity) {
		return ((Entity) entity).isRemoved();
	}

	@Override
	public boolean hostile(Object entity) {
		return entity instanceof Enemy;
	}

	@Override
	public boolean swungBack() {
		return mc().player != null && mc().player.getAttackStrengthScale(0.5f) > 0.9f;
	}

	@Override
	public int fish() {
		int n = 0;
		var inv = mc().player.getInventory();
		for (int i = 0; i < inv.getContainerSize(); i++) {
			ItemStack st = inv.getItem(i);
			if (st.isEmpty()) continue;
			String id = String.valueOf(BuiltInRegistries.ITEM.getKey(st.getItem()));
			if (id.endsWith(":cod") || id.endsWith(":salmon") || id.endsWith(":tropical_fish") || id.endsWith(":pufferfish")) n += st.getCount();
		}
		return n;
	}

	@Override
	public Map<String, Integer> bag() {
		Map<String, Integer> out = new HashMap<>();
		if (mc().player == null) return out;
		var inv = mc().player.getInventory();
		int n = Math.min(inv.getContainerSize(), 64);
		for (int i = 0; i < n; i++) {
			ItemStack s = inv.getItem(i);
			if (!s.isEmpty()) out.merge(s.getHoverName().getString(), s.getCount(), Integer::sum);
		}
		return out;
	}

	// ------------------------------------------------------------------ for the HUD

	@Override
	public boolean control(int which) {
		Options o = mc().options;
		return switch (which) {
			case KEY_FORWARD -> o.keyUp.isDown();
			case KEY_LEFT -> o.keyLeft.isDown();
			case KEY_BACK -> o.keyDown.isDown();
			case KEY_RIGHT -> o.keyRight.isDown();
			case KEY_JUMP -> o.keyJump.isDown();
			case KEY_ATTACK -> o.keyAttack.isDown();
			default -> o.keyUse.isDown();
		};
	}

	private static Thing thing(ItemStack s) {
		if (s.isEmpty()) return null;
		boolean wears = s.isDamageableItem();
		return new Thing(s.getHoverName().getString(), s.getCount(), wears ? s.getMaxDamage() : 0, wears ? s.getMaxDamage() - s.getDamageValue() : 0);
	}

	@Override
	public Thing held() {
		return mc().player == null ? null : thing(mc().player.getMainHandItem());
	}

	@Override
	public Thing[] armor() {
		Thing[] out = new Thing[4];
		LocalPlayer p = mc().player;
		if (p == null) return out;
		EquipmentSlot[] slots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
		for (int i = 0; i < 4; i++) out[i] = thing(p.getItemBySlot(slots[i]));
		return out;
	}

	@Override
	public String biome() {
		// "ResourceKey[minecraft:worldgen/biome / minecraft:dark_forest]"
		String key = mc().level.getBiome(mc().player.blockPosition()).unwrapKey().map(Object::toString).orElse("");
		int slash = key.lastIndexOf(" / ");
		return slash >= 0 ? key.substring(slash + 3).replace("]", "") : key;
	}

	@Override
	public int lightLevel() {
		return mc().level.getMaxLocalRawBrightness(mc().player.blockPosition());
	}

	@Override
	public long dayTime() {
		return mc().level == null ? -1 : Compat.dayTime();
	}

	@Override
	public int tabPing() {
		if (mc().player == null || mc().getConnection() == null) return -1;
		var info = mc().getConnection().getPlayerInfo(mc().player.getUUID());
		return info == null ? -1 : info.getLatency();
	}

	@Override
	public String server() {
		ServerData d = mc().getCurrentServer();
		return d == null ? null : d.ip;
	}

	@Override
	public Object connection() {
		return mc().getConnection();
	}

	@Override
	public boolean sendPing(long time) {
		try {
			return Pinger.send(time);
		} catch (Throwable t) {
			return false; // 1.20 and 1.20.1: no such packet
		}
	}

	/** Apart from the rest, so that Java only looks for the packet where there is one. */
	private static final class Pinger {
		static boolean send(long time) {
			var c = mc().getConnection();
			if (c == null) return true;
			c.send(new net.minecraft.network.protocol.ping.ServerboundPingRequestPacket(time));
			return true;
		}
	}

	// ------------------------------------------------------------------ singleplayer

	@Override
	public Object ownServer() {
		return mc().getSingleplayerServer();
	}

	@Override
	public String worldName() {
		return Compat.worldName();
	}

	@Override
	public int publishLan() {
		return Compat.publishLan();
	}

	@Override
	public void connect(String address, String name) throws Exception {
		Compat.connect(address, name);
	}

	// ------------------------------------------------------------------ the game's own options

	/** Not every option is in every version: a missing one throws, and the callers below make that "no such option". */
	@SuppressWarnings("unchecked")
	private static OptionInstance<Object> find(Opt o) throws ReflectiveOperationException {
		Options all = mc().options;
		return (OptionInstance<Object>) (OptionInstance<?>) switch (o) {
			case FOV -> all.fov();
			case SENSITIVITY -> all.sensitivity();
			case GAMMA -> all.gamma();
			case RENDER_DISTANCE -> all.renderDistance();
			case SIMULATION_DISTANCE -> all.simulationDistance();
			case FRAMERATE -> all.framerateLimit();
			case VSYNC -> all.enableVsync();
			case GRAPHICS -> Compat.graphics(all);
			case PARTICLES -> all.particles();
			case CLOUDS -> all.cloudStatus();
			case ENTITY_SHADOWS -> all.entityShadows();
			case SMOOTH_LIGHTING -> all.ambientOcclusion();
			case BIOME_BLEND -> all.biomeBlendRadius();
			case ENTITY_DISTANCE -> all.entityDistanceScaling();
			case TOGGLE_SPRINT -> all.toggleSprint();
			case TOGGLE_SNEAK -> all.toggleCrouch();
			case HURT_SHAKE -> all.damageTiltStrength();
			case VIEW_BOBBING -> all.bobView();
		};
	}

	@Override
	public Object option(Opt o) {
		try {
			Object v = find(o).get();
			return v instanceof Enum<?> e ? (Object) e.ordinal() : v;
		} catch (Throwable t) {
			return null;
		}
	}

	@Override
	public void setOption(Opt o, Object value) {
		try {
			OptionInstance<Object> i = find(o);
			if (i.get() instanceof Enum<?> e) {
				Object[] all = e.getDeclaringClass().getEnumConstants();
				int at = (Integer) value;
				if (at < 0 || at >= all.length) return;
				i.set(all[at]);
			} else {
				i.set(value);
			}
			mc().options.save();
		} catch (Throwable ignored) {
			// this version doesn't have it
		}
	}

	@Override
	public void bendOption(Opt o, Object value) {
		try {
			((OptionAccess) (Object) find(o)).nimbus$setRaw(value);
		} catch (Throwable ignored) {
			// this version doesn't have it
		}
	}
}
