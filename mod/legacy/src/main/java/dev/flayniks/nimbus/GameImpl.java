package dev.flayniks.nimbus;

import net.minecraft.client.gui.screens.multiplayer.JoinMultiplayerScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.ConnectScreen;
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
import net.minecraft.client.Options;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Abilities;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.player.PlayerModelPart;
import net.minecraft.world.item.ItemStack;
import org.lwjgl.glfw.GLFW;
//#if MC >= 11700
import net.minecraft.client.multiplayer.resolver.ServerAddress;
//#endif
//#if MC >= 11903
import net.minecraft.core.registries.BuiltInRegistries;
//#else
import net.minecraft.core.Registry;
//#endif
//#if MC >= 11900
import dev.flayniks.nimbus.mixin.OptionAccess;
import net.minecraft.client.OptionInstance;
//#elif MC >= 11400
import net.minecraft.client.ParticleStatus;
//#endif
//#if MC >= 11400
import net.minecraft.client.CloudStatus;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
//#if MC < 11903
import net.minecraft.client.AmbientOcclusionStatus;
//#endif
//#endif
//#if MC >= 11600
//#if MC < 11900
import net.minecraft.client.GraphicsStatus;
//#endif
//#endif

/** Minecraft 1.13.2 to 1.19.4, as Nimbus sees it. */
public final class GameImpl extends Game {
	private static Minecraft mc() {
		return Minecraft.getInstance();
	}

	private static Inventory bagOf(Player p) {
		//#if MC >= 11700
		return p.getInventory();
		//#else
		return p.inventory;
		//#endif
	}

	private static Abilities abilities(Player p) {
		//#if MC >= 11700
		return p.getAbilities();
		//#else
		return p.abilities;
		//#endif
	}

	private static BlockPos feet() {
		//#if MC >= 11600
		return mc().player.blockPosition();
		//#else
		return new BlockPos(mc().player);
		//#endif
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
		return net.minecraft.Util.getMillis();
	}

	@Override
	public void later(Runnable r) {
		//#if MC >= 11400
		mc().execute(r);
		//#else
		mc().addScheduledTask(r);
		//#endif
	}

	@Override
	public boolean keyDown(int key) {
		try {
			return GLFW.glfwGetKey(Compat.window().getWindow(), key) == GLFW.GLFW_PRESS;
		} catch (Throwable t) {
			return false;
		}
	}

	@Override
	public boolean mouseDown(boolean left) {
		return left ? mc().mouseHandler.isLeftPressed() : mc().mouseHandler.isRightPressed();
	}

	@Override
	public boolean focused() {
		return mc().isWindowActive();
	}

	@Override
	public int fps() {
		//#if MC >= 11903
		return mc().getFps();
		//#else
		// "60 fps T: ..."
		String s = mc().fpsString;
		int n = 0;
		for (int i = 0; s != null && i < s.length() && Character.isDigit(s.charAt(i)); i++) n = n * 10 + s.charAt(i) - '0';
		return n;
		//#endif
	}

	@Override
	public int[] framebuffer() {
		return new int[] {Compat.window().getWidth(), Compat.window().getHeight()};
	}

	// ------------------------------------------------------------------ screens

	@Override
	public Object screen() {
		return mc().screen;
	}

	@Override
	public void show(Object screen) {
		mc().setScreen((Screen) screen);
	}

	@Override
	public Object host(Page page) {
		return new PageScreen(page);
	}

	@Override
	public Page page(Object screen) {
		return screen instanceof PageScreen h ? h.page : null;
	}

	@Override
	public Kind kind(Object screen) {
		return screen instanceof ChatScreen ? Kind.CHAT : screen instanceof PauseScreen ? Kind.PAUSE : screen instanceof AbstractContainerScreen ? Kind.CONTAINER : Kind.OTHER;
	}

	@Override
	public boolean hudHidden() {
		return mc().options.hideGui;
	}

	@Override
	public int[] widgetAt(Object screen, int mx, int my) {
		if (!(screen instanceof Screen s)) return null;
		AbstractWidget w = hovered(s.children(), mx, my, 0);
		return w == null ? null : new int[] {Compat.x(w), Compat.y(w), w.getWidth(), Compat.height(w)};
	}

	/** The smallest button-sized widget under the mouse, looking inside lists too. */
	private static AbstractWidget hovered(List<? extends GuiEventListener> children, int mx, int my, int depth) {
		AbstractWidget best = null;
		for (GuiEventListener l : children) {
			AbstractWidget found = null;
			if (l instanceof AbstractWidget w && w.visible) {
				int h = Compat.height(w);
				if (mx >= Compat.x(w) && my >= Compat.y(w) && mx < Compat.x(w) + w.getWidth() && my < Compat.y(w) + h && h <= 40 && w.getWidth() <= 420) found = w;
			}
			//#if MC >= 11400
			if (found == null && depth < 3 && l instanceof ContainerEventHandler box) {
				try {
					found = hovered(box.children(), mx, my, depth + 1);
				} catch (Throwable ignored) {
					// not a list we can look into
				}
			}
			//#endif
			if (found != null && (best == null || found.getWidth() * Compat.height(found) < best.getWidth() * Compat.height(best))) best = found;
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
	public Object makePicture(int w, int h, String name) {
		return Compat.makePicture(w, h, name);
	}

	@Override
	public void paintPicture(Object id, int w, int h, byte[] rgba) throws IOException {
		Compat.paintPicture(id, w, h, rgba);
	}

	@Override
	public void pickPng(Consumer<String> done) {
		FilePicker.one(done);
	}

	@Override
	public void pickSkins(Consumer<List<Path>> done, Runnable fallback) {
		FilePicker.many(done, fallback);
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
		m.x = Compat.x(p);
		m.y = Compat.y(p);
		m.z = Compat.z(p);
		//#if MC >= 11700
		m.yaw = p.getYRot();
		//#else
		m.yaw = p.yRot;
		//#endif
		//#if MC >= 11400
		m.vy = p.getDeltaMovement().y;
		//#else
		m.vy = p.motionY;
		//#endif
		m.health = p.getHealth();
		m.alive = p.isAlive();
		m.food = p.getFoodData().getFoodLevel();
		m.xp = p.totalExperience;
		m.level = p.experienceLevel;
		m.progress = p.experienceProgress;
		m.slot = bagOf(p).selected;
		//#if MC >= 11600
		m.dimension = mc.level.dimension().location().toString();
		//#else
		m.dimension = String.valueOf(net.minecraft.world.level.dimension.DimensionType.getName(p.dimension));
		//#endif
		m.peaceful = mc.level.getDifficulty() == Difficulty.PEACEFUL;
		m.paused = mc.isPaused();
		m.players = players().size();
		m.creative = abilities(p).instabuild;
		m.spectator = p.isSpectator();
		m.flying = abilities(p).flying;
		m.riding = p.isPassenger();
		m.gliding = p.isFallFlying();
		m.water = p.isSwimming() || p.isInWater();
		m.climbing = climbing(p);
		m.ground = ground(p);
		m.sprinting = p.isSprinting();
		m.sleeping = p.isSleeping();
		m.usingItem = p.isUsingItem();
		m.fishing = p.fishing != null;
		return m;
	}

	private static boolean climbing(Player p) {
		//#if MC >= 11600
		return p.onClimbable();
		//#else
		return p.onLadder();
		//#endif
	}

	private static boolean ground(Player p) {
		//#if MC >= 11600
		return p.isOnGround();
		//#else
		return p.onGround;
		//#endif
	}

	@Override
	public Collection<?> players() {
		if (mc().level == null) return Collections.emptyList();
		//#if MC >= 11400
		return mc().level.players();
		//#else
		// someone whose surroundings were unloaded and loaded again stays in the game's list twice
		java.util.Map<UUID, Player> there = new java.util.LinkedHashMap<>();
		for (Player p : mc().level.players) if (!p.removed) there.put(p.getUUID(), p);
		return there.values();
		//#endif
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
		a.x = Compat.x(p);
		a.y = Compat.y(p);
		a.z = Compat.z(p);
		a.xo = p.xo;
		a.yo = p.yo;
		a.zo = p.zo;
		a.bodyYaw = p.yBodyRot;
		a.bodyYawO = p.yBodyRotO;
		a.headYaw = p.yHeadRot;
		a.headYawO = p.yHeadRotO;
		//#if MC >= 11700
		a.pitch = p.getXRot();
		//#else
		a.pitch = p.xRot;
		//#endif
		a.pitchO = p.xRotO;
		a.attack = p.getAttackAnim(pt);
		//#if MC >= 11904
		a.walk = p.walkAnimation.position(pt);
		a.walkSpeed = p.walkAnimation.speed(pt);
		//#else
		a.walk = p.animationPosition - p.animationSpeed * (1f - pt);
		a.walkSpeed = Math.min(1f, p.animationSpeedOld + (p.animationSpeed - p.animationSpeedOld) * pt);
		//#endif
		//#if MC >= 11500
		a.crouch = p.isCrouching();
		//#elif MC >= 11400
		a.crouch = p.isVisuallySneaking();
		//#else
		a.crouch = p.isSneaking();
		//#endif
		//#if MC >= 11400
		String pose = p.getPose().name();
		a.swim = pose.equals("SWIMMING");
		a.glide = pose.equals("FALL_FLYING");
		a.spin = pose.equals("SPIN_ATTACK");
		a.sleep = pose.equals("SLEEPING");
		//#else
		a.swim = p.getSwimAmount(pt) > 0f;
		a.glide = p.isFallFlying();
		a.spin = p.isAutoSpinAttack();
		a.sleep = p.isSleeping();
		//#endif
		a.sit = p.isPassenger();
		a.climb = climbing(p);
		a.ground = ground(p);
		a.water = p.isInWater();
		a.hurt = p.hurtTime > 0;
		if (a.sleep) {
			//#if MC >= 11400
			Direction bed = p.getBedOrientation();
			if (bed != null) {
				a.bed = true;
				a.bedX = bed.getStepX();
				a.bedZ = bed.getStepZ();
			}
			//#else
			int turn = Math.round(p.getBedOrientationInDegrees());
			a.bed = true;
			a.bedX = turn == 0 ? -1 : turn == 180 ? 1 : 0;
			a.bedZ = turn == 90 ? 1 : turn == 270 ? -1 : 0;
			//#endif
		}
		return a;
	}

	@Override
	public int skinLayers(Object player) {
		int bits = 0;
		for (PlayerModelPart part : PlayerModelPart.values()) if (((Player) player).isModelPartShown(part)) bits |= part.getMask();
		return bits;
	}

	@Override
	public void sendSkinLayers() {
		mc().options.broadcastOptions();
	}

	@Override
	public int light(Object player, float pt) {
		try {
			//#if MC >= 11500
			return mc().getEntityRenderDispatcher().getPackedLightCoords((Player) player, pt);
			//#else
			return ((Player) player).getLightColor();
			//#endif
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
		return entity instanceof LivingEntity l && l.getHealth() <= 0f;
	}

	@Override
	public boolean gone(Object entity) {
		//#if MC >= 11700
		return ((Entity) entity).isRemoved();
		//#else
		return ((Entity) entity).removed;
		//#endif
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
		Inventory inv = bagOf(mc().player);
		for (int i = 0; i < inv.getContainerSize(); i++) {
			ItemStack st = inv.getItem(i);
			if (st.isEmpty()) continue;
			//#if MC >= 11903
			String id = String.valueOf(BuiltInRegistries.ITEM.getKey(st.getItem()));
			//#else
			String id = String.valueOf(Registry.ITEM.getKey(st.getItem()));
			//#endif
			if (id.endsWith(":cod") || id.endsWith(":salmon") || id.endsWith(":tropical_fish") || id.endsWith(":pufferfish")) n += st.getCount();
		}
		return n;
	}

	@Override
	public Map<String, Integer> bag() {
		Map<String, Integer> out = new HashMap<>();
		if (mc().player == null) return out;
		Inventory inv = bagOf(mc().player);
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
		//#if MC >= 11900
		return nameOf(mc().level.getBiome(feet()).unwrapKey().map(Object::toString).orElse(""));
		//#elif MC >= 11600
		try {
			//#if MC >= 11800
			return nameOf(mc().level.getBiome(feet()).unwrapKey().map(Object::toString).orElse(""));
			//#else
			return String.valueOf(mc().level.registryAccess().registryOrThrow(Registry.BIOME_REGISTRY).getKey(mc().level.getBiome(feet())));
			//#endif
		} catch (LinkageError e) {
			return oldBiome();
		}
		//#else
		return String.valueOf(Registry.BIOME.getKey(mc().level.getBiome(feet())));
		//#endif
	}

	/** "ResourceKey[minecraft:worldgen/biome / minecraft:dark_forest]" */
	private static String nameOf(String key) {
		int slash = key.lastIndexOf(" / ");
		return slash >= 0 ? key.substring(slash + 3).replace("]", "") : key;
	}

	//#if MC >= 11600
	//#if MC < 11900
	private static java.lang.reflect.Method biomeAt;

	/** 1.18 and 1.18.1 give the biome itself, not a holder of it; 1.16 and 1.16.1 keep biomes with everything else. */
	@SuppressWarnings({"unchecked", "rawtypes"})
	private static String oldBiome() {
		try {
			if (biomeAt == null) {
				for (java.lang.reflect.Method m : mc().level.getClass().getMethods()) {
					if ((m.getName().equals("method_23753") || m.getName().equals("method_8310")) && m.getParameterCount() == 1) biomeAt = m;
				}
			}
			Object biome = biomeAt.invoke(mc().level, feet());
			//#if MC >= 11800
			return String.valueOf(((Registry) mc().level.registryAccess().registryOrThrow(Registry.BIOME_REGISTRY)).getKey(biome));
			//#else
			for (java.lang.reflect.Field f : Registry.class.getFields()) {
				Object r = java.lang.reflect.Modifier.isStatic(f.getModifiers()) ? f.get(null) : null;
				if (!(r instanceof Registry) || r instanceof net.minecraft.core.DefaultedRegistry) continue;
				Object key = ((Registry) r).getKey(biome);
				if (key != null) return key.toString();
			}
			return null;
			//#endif
		} catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
			return null;
		}
	}
	//#endif
	//#endif

	@Override
	public int lightLevel() {
		return mc().level.getMaxLocalRawBrightness(feet());
	}

	@Override
	public long dayTime() {
		return mc().level == null ? -1 : mc().level.getDayTime();
	}

	@Override
	public int tabPing() {
		if (mc().player == null || mc().getConnection() == null) return -1;
		PlayerInfo info = mc().getConnection().getPlayerInfo(mc().player.getUUID());
		return info == null ? -1 : info.getLatency();
	}

	/** Joined straight from the launcher, some versions don't note which server it is. */
	private static String address() {
		if (mc().getSingleplayerServer() != null || mc().getConnection() == null) return null;
		if (!(mc().getConnection().getConnection().getRemoteAddress() instanceof java.net.InetSocketAddress at)) return null;
		return at.getHostString() + (at.getPort() == 25565 ? "" : ":" + at.getPort());
	}

	@Override
	public String server() {
		ServerData d = mc().getCurrentServer();
		return d == null ? address() : d.ip;
	}

	@Override
	public Object connection() {
		return mc().getConnection();
	}

	/** There's no such packet in these versions. */
	@Override
	public boolean sendPing(long time) {
		return false;
	}

	// ------------------------------------------------------------------ singleplayer

	@Override
	public Object ownServer() {
		return mc().getSingleplayerServer();
	}

	@Override
	public String worldName() {
		try {
			//#if MC >= 11600
			return mc().getSingleplayerServer().getWorldData().getLevelName();
			//#else
			return mc().getSingleplayerServer().getLevelName();
			//#endif
		} catch (Throwable t) {
			return "World";
		}
	}

	@Override
	public int publishLan() {
		try {
			IntegratedServer server = mc().getSingleplayerServer();
			if (server == null) return -1;
			if (server.isPublished()) return server.getPort();
			int port = net.minecraft.util.HttpUtil.getAvailablePort();
			return server.publishServer(server.getDefaultGameType(), false, port) ? port : -1;
		} catch (Throwable t) {
			return -1;
		}
	}

	@Override
	public void connect(String address, String name) {
		Minecraft mc = mc();
		if (mc.level != null) {
			mc.level.disconnect();
			//#if MC >= 11400
			mc.clearLevel();
			//#else
			mc.setLevel(null);
			//#endif
		}
		ServerData to = new ServerData(name, address, false);
		Screen back = new JoinMultiplayerScreen(new TitleScreen());
		//#if MC >= 11700
		ConnectScreen.startConnecting(back, mc, ServerAddress.parseString(address), to);
		//#else
		mc.setScreen(new ConnectScreen(back, mc, to));
		//#endif
	}

	// ------------------------------------------------------------------ the game's own options

	//#if MC >= 11900
	/** Null where the version has no such option. */
	@SuppressWarnings("unchecked")
	private static OptionInstance<Object> find(Opt o) {
		Options all = mc().options;
		return (OptionInstance<Object>) (OptionInstance<?>) switch (o) {
			case FOV -> all.fov();
			case SENSITIVITY -> all.sensitivity();
			case GAMMA -> all.gamma();
			case RENDER_DISTANCE -> all.renderDistance();
			case SIMULATION_DISTANCE -> all.simulationDistance();
			case FRAMERATE -> all.framerateLimit();
			case VSYNC -> all.enableVsync();
			case GRAPHICS -> all.graphicsMode();
			case PARTICLES -> all.particles();
			case CLOUDS -> all.cloudStatus();
			case ENTITY_SHADOWS -> all.entityShadows();
			case SMOOTH_LIGHTING -> all.ambientOcclusion();
			case BIOME_BLEND -> all.biomeBlendRadius();
			case ENTITY_DISTANCE -> all.entityDistanceScaling();
			case TOGGLE_SPRINT -> all.toggleSprint();
			case TOGGLE_SNEAK -> all.toggleCrouch();
			//#if MC >= 11904
			case HURT_SHAKE -> all.damageTiltStrength();
			//#else
			case HURT_SHAKE -> null;
			//#endif
			case VIEW_BOBBING -> all.bobView();
		};
	}

	//#if MC < 11600
	@Override
	public boolean fabulous() {
		return false;
	}
	//#endif

	@Override
	public Object option(Opt o) {
		try {
			Object v = find(o).get();
			//#if MC < 11903
			if (v instanceof AmbientOcclusionStatus) return v != AmbientOcclusionStatus.OFF;
			//#endif
			return v instanceof Enum<?> e ? (Object) e.ordinal() : v;
		} catch (Throwable t) {
			return null;
		}
	}

	@Override
	public void setOption(Opt o, Object value) {
		try {
			OptionInstance<Object> i = find(o);
			//#if MC < 11903
			if (o == Opt.SMOOTH_LIGHTING) i.set((Boolean) value ? AmbientOcclusionStatus.MAX : AmbientOcclusionStatus.OFF);
			else
			//#endif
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
	//#else
	@Override
	public Object option(Opt which) {
		Options o = mc().options;
		return switch (which) {
			case FOV -> (Object) (int) Math.round(o.fov);
			case SENSITIVITY -> o.sensitivity;
			case GAMMA -> o.gamma;
			case RENDER_DISTANCE -> o.renderDistance;
			case FRAMERATE -> o.framerateLimit;
			case VSYNC -> o.enableVsync;
			//#if MC >= 11400
			case PARTICLES -> o.particles.ordinal();
			case CLOUDS -> o.renderClouds.ordinal();
			case SMOOTH_LIGHTING -> o.ambientOcclusion != AmbientOcclusionStatus.OFF;
			//#else
			case PARTICLES -> o.particles;
			case CLOUDS -> o.renderClouds;
			case SMOOTH_LIGHTING -> o.ambientOcclusion != 0;
			//#endif
			case ENTITY_SHADOWS -> o.entityShadows;
			case BIOME_BLEND -> o.biomeBlendRadius;
			case VIEW_BOBBING -> o.bobView;
			//#if MC >= 11600
			case GRAPHICS -> o.graphicsMode.ordinal();
			case ENTITY_DISTANCE -> (double) o.entityDistanceScaling;
			//#else
			case GRAPHICS -> o.fancyGraphics ? 1 : 0;
			//#endif
			//#if MC >= 11500
			case TOGGLE_SPRINT -> o.toggleSprint;
			case TOGGLE_SNEAK -> o.toggleCrouch;
			//#endif
			//#if MC >= 11800
			case SIMULATION_DISTANCE -> o.simulationDistance;
			//#endif
			default -> null;
		};
	}

	private static double number(Object v) {
		return ((Number) v).doubleValue();
	}

	private static int whole(Object v) {
		return ((Number) v).intValue();
	}

	@Override
	public void setOption(Opt which, Object value) {
		Options o = mc().options;
		try {
			switch (which) {
				case FOV, SENSITIVITY, GAMMA -> bendOption(which, value);
				case RENDER_DISTANCE -> {
					o.renderDistance = Math.max(2, Math.min(32, whole(value)));
					mc().levelRenderer.needsUpdate();
				}
				case FRAMERATE -> {
					o.framerateLimit = Math.max(10, Math.min(260, whole(value)));
					//#if MC >= 11400
					Compat.window().setFramerateLimit(o.framerateLimit);
					//#endif
				}
				case VSYNC -> {
					o.enableVsync = (Boolean) value;
					//#if MC >= 11400
					Compat.window().updateVsync(o.enableVsync);
					//#else
					Compat.window().updateVsync();
					//#endif
				}
				//#if MC >= 11400
				case PARTICLES -> o.particles = ParticleStatus.values()[whole(value)];
				case CLOUDS -> o.renderClouds = CloudStatus.values()[whole(value)];
				//#else
				case PARTICLES -> o.particles = Math.max(0, Math.min(2, whole(value)));
				case CLOUDS -> o.renderClouds = Math.max(0, Math.min(2, whole(value)));
				//#endif
				case ENTITY_SHADOWS -> o.entityShadows = (Boolean) value;
				case SMOOTH_LIGHTING -> {
					//#if MC >= 11400
					o.ambientOcclusion = (Boolean) value ? AmbientOcclusionStatus.MAX : AmbientOcclusionStatus.OFF;
					//#else
					o.ambientOcclusion = (Boolean) value ? 2 : 0;
					//#endif
					mc().levelRenderer.allChanged();
				}
				case BIOME_BLEND -> {
					o.biomeBlendRadius = Math.max(0, Math.min(7, whole(value)));
					mc().levelRenderer.allChanged();
				}
				case VIEW_BOBBING -> o.bobView = (Boolean) value;
				case GRAPHICS -> {
					//#if MC >= 11600
					o.graphicsMode = GraphicsStatus.values()[whole(value)];
					//#else
					if (whole(value) > 1) return;
					o.fancyGraphics = whole(value) == 1;
					//#endif
					mc().levelRenderer.allChanged();
				}
				//#if MC >= 11600
				case ENTITY_DISTANCE -> o.entityDistanceScaling = (float) Math.max(0.5, Math.min(5.0, number(value)));
				//#endif
				//#if MC >= 11500
				case TOGGLE_SPRINT -> o.toggleSprint = (Boolean) value;
				case TOGGLE_SNEAK -> o.toggleCrouch = (Boolean) value;
				//#endif
				//#if MC >= 11800
				case SIMULATION_DISTANCE -> o.simulationDistance = Math.max(5, Math.min(32, whole(value)));
				//#endif
				default -> {
					return;
				}
			}
			o.save();
		} catch (Throwable ignored) {
			// not a value it takes
		}
	}

	@Override
	public void bendOption(Opt which, Object value) {
		Options o = mc().options;
		switch (which) {
			case FOV -> o.fov = number(value);
			case SENSITIVITY -> o.sensitivity = number(value);
			case GAMMA -> o.gamma = number(value);
			default -> {
				// nothing else is ever bent
			}
		}
	}
	//#endif
}
