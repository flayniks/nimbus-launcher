package dev.flayniks.nimbus;

import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.GuiConnecting;
import net.minecraft.client.gui.GuiMultiplayer;
import net.minecraft.client.gui.GuiMainMenu;
import java.io.IOException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.gui.GuiChat;
import net.minecraft.client.gui.GuiIngameMenu;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.inventory.GuiContainer;
import net.minecraft.client.settings.GameSettings;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.monster.IMob;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.entity.player.InventoryPlayer;
import net.minecraft.item.ItemStack;
import net.minecraft.server.integrated.IntegratedServer;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.Display;
import org.lwjgl.opengl.GL11;
//#if MC >= 10800
import net.minecraft.client.network.NetworkPlayerInfo;
import net.minecraft.entity.player.EnumPlayerModelParts;
import net.minecraft.util.math.BlockPos;
//#else
import net.minecraft.client.gui.GuiPlayerInfo;
//#endif

/** Minecraft 1.6.1 to 1.12.2, as Nimbus sees it. */
public final class GameImpl extends Game {
	private static Minecraft mc() {
		return Minecraft.getMinecraft();
	}

	/** Where someone's feet are above the ground's zero: 1.7.10 counts your own from your eyes. */
	private static double sink(Entity e) {
		//#if MC >= 10800
		return 0;
		//#else
		return e.yOffset;
		//#endif
	}

	// ------------------------------------------------------------------ the program

	@Override
	public Path dir() {
		Minecraft mc = mc();
		return mc == null || mc.gameDir == null ? Paths.get("").toAbsolutePath() : mc.gameDir.toPath().toAbsolutePath().normalize();
	}

	@Override
	public String token() {
		//#if MC >= 10700
		return mc().getSession().getToken();
		//#else
		return session(1);
		//#endif
	}

	//#if MC < 10700
	/** 1.6 knows only one long word about you: "token:", the token, ":" and your id. */
	private static String session(int part) {
		String s = mc().getSession().getSessionID();
		String[] p = s == null ? new String[0] : s.split(":");
		return p.length > part ? p[part] : "";
	}

	private static UUID mine;

	/** It doesn't know anyone else's id, only names; so theirs is the one a name has where nobody signs in. */
	private static UUID idOf(String name) {
		if (mine == null) {
			String id = session(2);
			mine = id.length() == 32 ? UUID.fromString(id.replaceFirst("(.{8})(.{4})(.{4})(.{4})(.{12})", "$1-$2-$3-$4-$5")) : new UUID(0, 0);
		}
		if (mine.getMostSignificantBits() != 0 && name.equals(mc().getSession().getUsername())) return mine;
		return IDS.computeIfAbsent(name, n -> UUID.nameUUIDFromBytes(("OfflinePlayer:" + n).getBytes(java.nio.charset.StandardCharsets.UTF_8)));
	}

	private static final Map<String, UUID> IDS = new java.util.concurrent.ConcurrentHashMap<>();
	//#endif

	@Override
	public long millis() {
		return Minecraft.getSystemTime();
	}

	private static final java.util.Queue<Runnable> LATER = new java.util.concurrent.ConcurrentLinkedQueue<>();

	@Override
	public void later(Runnable r) {
		LATER.add(r); // the game itself has a list like this only since 1.7.10
	}

	/** Once a tick, on the game's own thread. */
	static void runLater() {
		for (Runnable r; (r = LATER.poll()) != null;) r.run();
	}

	@Override
	public boolean keyDown(int key) {
		try {
			return Keyboard.isKeyDown(Keys.old(key));
		} catch (Throwable t) {
			return false;
		}
	}

	@Override
	public boolean mouseDown(boolean left) {
		try {
			return Mouse.isButtonDown(left ? 0 : 1);
		} catch (Throwable t) {
			return false;
		}
	}

	@Override
	public boolean focused() {
		return Display.isActive();
	}

	@Override
	public int fps() {
		//#if MC >= 10800
		return Minecraft.getDebugFPS();
		//#else
		// "60 fps, 0 chunk updates"
		String s = mc().debug;
		int n = 0;
		for (int i = 0; s != null && i < s.length() && Character.isDigit(s.charAt(i)); i++) n = n * 10 + s.charAt(i) - '0';
		return n;
		//#endif
	}

	@Override
	public int[] framebuffer() {
		return new int[] {mc().displayWidth, mc().displayHeight};
	}

	// ------------------------------------------------------------------ screens

	@Override
	public Object screen() {
		return mc().currentScreen;
	}

	@Override
	public void show(Object screen) {
		mc().displayGuiScreen((GuiScreen) screen);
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
		return screen instanceof GuiChat ? Kind.CHAT : screen instanceof GuiIngameMenu ? Kind.PAUSE : screen instanceof GuiContainer ? Kind.CONTAINER : Kind.OTHER;
	}

	@Override
	public boolean hudHidden() {
		return mc().gameSettings.hideGUI;
	}

	@Override
	public int[] widgetAt(Object screen, int mx, int my) {
		if (!(screen instanceof GuiScreen s)) return null;
		MenuButtons ours = Hooks.menuOf(s);
		int[] best = ours == null ? null : ours.at(mx, my);
		if (best != null) return best;
		for (int[] b : Buttons.of(s)) if (Ui.inside(mx, my, b[0], b[1], b[0] + b[2], b[1] + b[3]) && b[3] <= 40 && b[2] <= 420) return b;
		return null;
	}

	// ------------------------------------------------------------------ pictures

	@Override
	public Object makeTexture(byte[] png, String name) throws IOException {
		return Compat.makeTexture(png, false);
	}

	@Override
	public void releaseTexture(Object id) {
		GL11.glDeleteTextures((Integer) id);
	}

	@Override
	public Object makePicture(int w, int h, String name) {
		return Compat.paint(0, w, h, new byte[w * h * 4]);
	}

	@Override
	public void paintPicture(Object id, int w, int h, byte[] rgba) {
		Compat.paint((Integer) id, w, h, rgba);
	}

	@Override
	public void pickPng(Consumer<String> done) {
		String path = null;
		try {
			path = AskFile.png("Choose a background picture", false);
		} catch (Throwable ignored) {
			// no dialog on this system
		}
		done.accept(path);
	}

	@Override
	public void pickSkins(Consumer<List<Path>> done, Runnable fallback) {
		Thread t = new Thread(() -> {
			List<Path> out = new ArrayList<>();
			boolean failed = false;
			try {
				String res = AskFile.png("Add skins to your Nimbus wardrobe", true);
				if (res != null) for (String p : res.split("\\|")) if (!p.trim().isEmpty()) out.add(Paths.get(p));
			} catch (Throwable e) {
				failed = true;
			}
			boolean fail = failed;
			later(() -> {
				done.accept(out);
				if (fail) fallback.run();
			});
		}, "Nimbus file picker");
		t.setDaemon(true);
		t.start();
	}

	// ------------------------------------------------------------------ the world

	@Override
	public Object world() {
		return mc().world;
	}

	@Override
	public Object self() {
		return mc().player;
	}

	private static boolean gliding(EntityLivingBase p) {
		//#if MC >= 10900
		return p.isElytraFlying();
		//#else
		return false;
		//#endif
	}

	private static boolean spectator(EntityPlayer p) {
		//#if MC >= 10800
		return p.isSpectator();
		//#else
		return false;
		//#endif
	}

	@Override
	public Me me() {
		Minecraft mc = mc();
		EntityPlayerSP p = mc.player;
		if (p == null || mc.world == null) return null;
		Me m = new Me();
		m.x = p.posX;
		m.y = p.posY - sink(p);
		m.z = p.posZ;
		m.yaw = p.rotationYaw;
		m.vy = p.motionY;
		m.health = p.getHealth();
		m.alive = p.isEntityAlive();
		m.food = p.getFoodStats().getFoodLevel();
		m.xp = p.experienceTotal;
		m.level = p.experienceLevel;
		m.progress = p.experience;
		m.slot = p.inventory.currentItem;
		m.dimension = p.dimension == 0 ? "minecraft:overworld" : p.dimension == -1 ? "minecraft:the_nether" : p.dimension == 1 ? "minecraft:the_end" : "dimension " + p.dimension;
		//#if MC >= 10800
		m.peaceful = mc.world.getDifficulty() == net.minecraft.world.EnumDifficulty.PEACEFUL;
		//#elif MC >= 10700
		m.peaceful = mc.world.difficultySetting == net.minecraft.world.EnumDifficulty.PEACEFUL;
		//#else
		m.peaceful = mc.world.difficultySetting == 0;
		//#endif
		//#if MC >= 10700
		m.paused = mc.isGamePaused();
		//#else
		m.paused = mc.currentScreen != null && mc.currentScreen.doesGuiPauseGame() && mc.getIntegratedServer() != null && !mc.getIntegratedServer().getPublic();
		//#endif
		m.players = present().size();
		m.creative = p.capabilities.isCreativeMode;
		m.spectator = spectator(p);
		m.flying = p.capabilities.isFlying;
		m.riding = p.isRiding();
		m.gliding = gliding(p);
		m.water = p.isInWater();
		m.climbing = p.isOnLadder();
		m.ground = p.onGround;
		m.sprinting = p.isSprinting();
		m.sleeping = p.isPlayerSleeping();
		//#if MC >= 10900
		m.usingItem = p.isHandActive();
		//#else
		m.usingItem = p.isUsingItem();
		//#endif
		m.fishing = p.fishEntity != null;
		return m;
	}

	/**
	 * The players who are really there. The game's own list isn't quite that: one whose chunk went away and came back
	 * is in it twice, and when they leave for good only one of the two is taken out.
	 */
	private static List<EntityPlayer> present() {
		List<EntityPlayer> all = new ArrayList<>();
		if (mc().world == null) return all;
		for (Object p : mc().world.playerEntities) if (!((EntityPlayer) p).isDead && !all.contains(p)) all.add((EntityPlayer) p);
		return all;
	}

	@Override
	public Collection<?> players() {
		return present();
	}

	@Override
	public boolean isPlayer(Object entity) {
		return entity instanceof EntityPlayer;
	}

	@Override
	public UUID uuid(Object player) {
		//#if MC >= 10700
		return ((EntityPlayer) player).getUniqueID();
		//#else
		return idOf(((EntityPlayer) player).getName());
		//#endif
	}

	@Override
	public String name(Object player) {
		return ((EntityPlayer) player).getName();
	}

	@Override
	public boolean unseen(Object player) {
		return ((EntityPlayer) player).isInvisible() || spectator((EntityPlayer) player);
	}

	@Override
	public Avatar avatar(Object player, float pt) {
		EntityPlayer p = (EntityPlayer) player;
		Avatar a = new Avatar();
		double sink = sink(p);
		a.x = p.posX;
		a.y = p.posY - sink;
		a.z = p.posZ;
		// where the game itself draws them between ticks
		a.xo = p.lastTickPosX;
		a.yo = p.lastTickPosY - sink;
		a.zo = p.lastTickPosZ;
		a.bodyYaw = p.renderYawOffset;
		a.bodyYawO = p.prevRenderYawOffset;
		a.headYaw = p.rotationYawHead;
		a.headYawO = p.prevRotationYawHead;
		a.pitch = p.rotationPitch;
		a.pitchO = p.prevRotationPitch;
		a.attack = p.getSwingProgress(pt);
		a.walk = p.limbSwing - p.limbSwingAmount * (1f - pt);
		a.walkSpeed = Math.min(1f, p.prevLimbSwingAmount + (p.limbSwingAmount - p.prevLimbSwingAmount) * pt);
		a.crouch = p.isSneaking();
		a.glide = gliding(p);
		a.sleep = p.isPlayerSleeping();
		a.sit = p.isRiding();
		a.climb = p.isOnLadder();
		a.ground = p.onGround;
		a.water = p.isInWater();
		a.hurt = p.hurtTime > 0;
		if (a.sleep) {
			int turn = Math.round(p.getBedOrientationInDegrees());
			a.bed = true;
			a.bedX = turn == 0 ? -1 : turn == 180 ? 1 : 0;
			a.bedZ = turn == 90 ? 1 : turn == 270 ? -1 : 0;
		}
		return a;
	}

	@Override
	public int skinLayers(Object player) {
		//#if MC >= 10800
		int bits = 0;
		for (EnumPlayerModelParts part : EnumPlayerModelParts.values()) if (((EntityPlayer) player).isWearing(part)) bits |= part.getPartMask();
		return bits;
		//#else
		// there are none yet, so a model's powers show on your own screen only
		return player == mc().player ? ModelState.layers(127) : 127;
		//#endif
	}

	@Override
	public void sendSkinLayers() {
		mc().gameSettings.sendSettingsToServer();
	}

	@Override
	public int light(Object player, float pt) {
		try {
			EntityPlayer p = (EntityPlayer) player;
			//#if MC >= 10800
			return p.world.getCombinedLight(new BlockPos(p.posX, p.posY + p.getEyeHeight(), p.posZ), 0);
			//#else
			return p.getBrightnessForRender(pt);
			//#endif
		} catch (Throwable t) {
			return CosmeticMesh.FULL_BRIGHT;
		}
	}

	@Override
	public boolean living(Object entity) {
		return entity instanceof EntityLivingBase;
	}

	@Override
	public boolean dead(Object entity) {
		return entity instanceof EntityLivingBase l && l.getHealth() <= 0f;
	}

	@Override
	public boolean gone(Object entity) {
		return ((Entity) entity).isDead;
	}

	@Override
	public boolean hostile(Object entity) {
		return entity instanceof IMob;
	}

	@Override
	public boolean swungBack() {
		//#if MC >= 10900
		return mc().player != null && mc().player.getCooledAttackStrength(0.5f) > 0.9f;
		//#else
		return true;
		//#endif
	}

	// ------------------------------------------------------------------ what you carry

	private static boolean none(ItemStack s) {
		//#if MC >= 11100
		return s == null || s.isEmpty();
		//#else
		return s == null;
		//#endif
	}

	private static int count(ItemStack s) {
		//#if MC >= 11100
		return s.getCount();
		//#else
		return s.stackSize;
		//#endif
	}

	@Override
	public int fish() {
		int n = 0;
		InventoryPlayer inv = mc().player.inventory;
		for (int i = 0; i < inv.getSizeInventory(); i++) {
			ItemStack s = inv.getStackInSlot(i);
			if (none(s)) continue;
			//#if MC >= 10700
			if (String.valueOf(net.minecraft.item.Item.REGISTRY.getNameForObject(s.getItem())).endsWith(":fish")) n += count(s);
			//#else
			if (s.itemID == 349) n += count(s);
			//#endif
		}
		return n;
	}

	@Override
	public Map<String, Integer> bag() {
		Map<String, Integer> out = new HashMap<>();
		if (mc().player == null) return out;
		InventoryPlayer inv = mc().player.inventory;
		int n = Math.min(inv.getSizeInventory(), 64);
		for (int i = 0; i < n; i++) {
			ItemStack s = inv.getStackInSlot(i);
			if (!none(s)) out.merge(s.getDisplayName(), count(s), Integer::sum);
		}
		return out;
	}

	private static Thing thing(ItemStack s) {
		if (none(s)) return null;
		boolean wears = s.isItemStackDamageable();
		return new Thing(s.getDisplayName(), count(s), wears ? s.getMaxDamage() : 0, wears ? s.getMaxDamage() - s.getItemDamage() : 0);
	}

	@Override
	public Thing held() {
		return mc().player == null ? null : thing(mc().player.inventory.getCurrentItem());
	}

	@Override
	public Thing[] armor() {
		Thing[] out = new Thing[4];
		if (mc().player == null) return out;
		for (int i = 0; i < 4; i++) out[i] = thing(mc().player.inventory.armorItemInSlot(3 - i));
		return out;
	}

	// ------------------------------------------------------------------ for the HUD

	private static boolean down(net.minecraft.client.settings.KeyBinding k) {
		//#if MC >= 10700
		return k.isKeyDown();
		//#else
		return k.pressed;
		//#endif
	}

	@Override
	public boolean control(int which) {
		GameSettings o = mc().gameSettings;
		return switch (which) {
			case KEY_FORWARD -> down(o.keyBindForward);
			case KEY_LEFT -> down(o.keyBindLeft);
			case KEY_BACK -> down(o.keyBindBack);
			case KEY_RIGHT -> down(o.keyBindRight);
			case KEY_JUMP -> down(o.keyBindJump);
			case KEY_ATTACK -> down(o.keyBindAttack);
			default -> down(o.keyBindUseItem);
		};
	}

	//#if MC >= 10800
	private static BlockPos feet() {
		EntityPlayerSP p = mc().player;
		return new BlockPos(p.posX, p.posY, p.posZ);
	}
	//#else
	private static int floor(double v) {
		return (int) Math.floor(v);
	}
	//#endif

	//#if MC >= 10900
	/** 1.9 still has biomes the way 1.8 did. */
	private static String oldBiome() {
		try {
			Object b = net.minecraft.world.World.class.getMethod("func_180494_b", BlockPos.class).invoke(mc().world, feet());
			for (Class<?> c = b.getClass(); c != null; c = c.getSuperclass()) {
				for (java.lang.reflect.Field f : c.getDeclaredFields()) {
					if (!f.getName().equals("field_76791_y")) continue;
					f.setAccessible(true);
					return (String) f.get(b);
				}
			}
			return "?";
		} catch (ReflectiveOperationException e) {
			return "?";
		}
	}
	//#endif

	@Override
	public String biome() {
		//#if MC >= 10900
		try {
			return mc().world.getBiome(feet()).getBiomeName();
		} catch (LinkageError e) {
			return oldBiome();
		}
		//#elif MC >= 10800
		return mc().world.getBiome(feet()).biomeName;
		//#else
		return mc().world.getBiomeGenForCoords(floor(mc().player.posX), floor(mc().player.posZ)).biomeName;
		//#endif
	}

	@Override
	public int lightLevel() {
		//#if MC >= 10800
		return mc().world.getLightFromNeighbors(feet());
		//#else
		EntityPlayerSP p = mc().player;
		return mc().world.getBlockLightValue(floor(p.posX), floor(p.boundingBox.minY), floor(p.posZ));
		//#endif
	}

	@Override
	public long dayTime() {
		return mc().world == null ? -1 : mc().world.getWorldTime();
	}

	@Override
	public int tabPing() {
		if (mc().player == null || mc().getConnection() == null) return -1;
		//#if MC >= 10800
		NetworkPlayerInfo info = mc().getConnection().getPlayerInfo(mc().player.getUniqueID());
		return info == null ? -1 : info.getResponseTime();
		//#else
		for (Object o : mc().getConnection().playerInfoList) {
			GuiPlayerInfo info = (GuiPlayerInfo) o;
			if (info.name.equals(mc().player.getName())) return info.responseTime;
		}
		return -1;
		//#endif
	}

	//#if MC < 10700
	private static java.lang.reflect.Field serverField;
	//#endif

	/** Joined straight from the launcher, the game doesn't note which server it is. */
	private static String address() {
		if (mc().getIntegratedServer() != null || mc().getConnection() == null) return null;
		java.net.SocketAddress a = mc().getConnection().getNetworkManager().getRemoteAddress();
		if (!(a instanceof java.net.InetSocketAddress)) return null;
		java.net.InetSocketAddress at = (java.net.InetSocketAddress) a;
		return at.getHostString() + (at.getPort() == 25565 ? "" : ":" + at.getPort());
	}

	@Override
	public String server() {
		//#if MC >= 10700
		return mc().getCurrentServerData() == null ? address() : mc().getCurrentServerData().serverIP;
		//#else
		try {
			if (serverField == null) {
				serverField = Minecraft.class.getDeclaredField("field_71422_O");
				serverField.setAccessible(true);
			}
			net.minecraft.client.multiplayer.ServerData at = (net.minecraft.client.multiplayer.ServerData) serverField.get(mc());
			return at == null ? address() : at.serverIP;
		} catch (ReflectiveOperationException e) {
			return null;
		}
		//#endif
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

	private static int lanPort = -1;
	private static Object lanServer;

	@Override
	public Object ownServer() {
		return mc().getIntegratedServer();
	}

	@Override
	public String worldName() {
		try {
			return mc().getIntegratedServer().getWorldName();
		} catch (Throwable t) {
			return "World";
		}
	}

	@Override
	public int publishLan() {
		try {
			IntegratedServer server = mc().getIntegratedServer();
			if (server == null) return -1;
			if (lanServer == server && lanPort > 0) return lanPort;
			String port = server.shareToLAN(server.getGameType(), false);
			if (port == null) return -1;
			lanServer = server;
			return lanPort = Integer.parseInt(port);
		} catch (Throwable t) {
			return -1;
		}
	}

	@Override
	public void connect(String address, String name) throws Exception {
		Minecraft mc = mc();
		if (mc.world != null) {
			mc.world.sendQuittingDisconnectingPacket();
			mc.loadWorld(null);
		}
		ServerData to = null;
		for (java.lang.reflect.Constructor<?> k : ServerData.class.getConstructors()) {
			Class<?>[] p = k.getParameterTypes();
			if (p.length < 2 || p[0] != String.class || p[1] != String.class) continue;
			if (p.length == 2) to = (ServerData) k.newInstance(name, address);
			else if (p.length == 3 && p[2] == boolean.class) to = (ServerData) k.newInstance(name, address, false);
		}
		GuiScreen back = new GuiMultiplayer(new GuiMainMenu());
		// Forge has to know, or its half of the handshake never starts
		for (String at : new String[] {"net.minecraftforge.fml.client.FMLClientHandler", "cpw.mods.fml.client.FMLClientHandler"}) {
			try {
				Class<?> forge = Class.forName(at);
				Object it = forge.getMethod("instance").invoke(null);
				forge.getMethod("connectToServer", GuiScreen.class, ServerData.class).invoke(it, back, to);
				return;
			} catch (ClassNotFoundException | NoSuchMethodException e) {
				// 1.6 doesn't need telling
			}
		}
		mc.displayGuiScreen(new GuiConnecting(back, mc, to));
	}

	// ------------------------------------------------------------------ the game's own options

	@Override
	public boolean fabulous() {
		return false;
	}

	//#if MC < 10800
	@Override
	public boolean sharesLayers() {
		return false;
	}
	//#endif

	@Override
	public Object option(Opt which) {
		try {
			return read(which);
		} catch (LinkageError e) {
			return null; // 1.8 itself hasn't got all that 1.8.9 has
		}
	}

	/** Up to 1.7.2 it's kept from 0 to 1, for 70 to 110 degrees; since then as it is. */
	private static float fov(GameSettings o) {
		//#if MC >= 10800
		return o.fovSetting;
		//#else
		if (o.fovSetting >= 20f) sinceFov = true;
		return sinceFov ? o.fovSetting : 70f + o.fovSetting * 40f;
		//#endif
	}

	//#if MC < 10800
	private static boolean sinceFov;
	//#endif

	//#if MC < 10700
	/** 1.6 has four distances, in chunks, and three caps, in frames. */
	private static final int[] FAR = {16, 8, 4, 2};
	private static final int[] FAST = {260, 120, 35};

	/** The one of `all` to go to from `now` when asked for `want`: the nearest, but never the same one. */
	private static int step(int[] all, int now, int want) {
		int best = now;
		for (int i = 0; i < all.length; i++) {
			if (i == now || (all[i] > all[now]) != (want > all[now]) || want == all[now]) continue;
			if (best == now || Math.abs(all[i] - want) < Math.abs(all[best] - want)) best = i;
		}
		return best;
	}
	//#endif

	private static Object read(Opt which) {
		GameSettings o = mc().gameSettings;
		return switch (which) {
			case FOV -> (Object) Math.round(fov(o));
			case SENSITIVITY -> (double) o.mouseSensitivity;
			case GAMMA -> (double) o.gammaSetting;
			//#if MC >= 10700
			case RENDER_DISTANCE -> o.renderDistanceChunks;
			case FRAMERATE -> o.limitFramerate;
			//#else
			case RENDER_DISTANCE -> FAR[o.renderDistance & 3];
			case FRAMERATE -> FAST[Math.floorMod(o.limitFramerate, 3)];
			//#endif
			case VSYNC -> o.enableVsync;
			case PARTICLES -> o.particleSetting;
			//#if MC >= 10800
			case CLOUDS -> o.clouds;
			//#else
			case CLOUDS -> o.clouds ? o.fancyGraphics ? 2 : 1 : 0;
			//#endif
			case SMOOTH_LIGHTING -> o.ambientOcclusion != 0;
			case VIEW_BOBBING -> o.viewBobbing;
			case GRAPHICS -> o.fancyGraphics ? 1 : 0;
			//#if MC >= 10800
			case ENTITY_SHADOWS -> o.entityShadows;
			//#endif
			default -> null;
		};
	}

	private static int whole(Object v) {
		return ((Number) v).intValue();
	}

	@Override
	public void setOption(Opt which, Object value) {
		GameSettings o = mc().gameSettings;
		try {
			switch (which) {
				case FOV, SENSITIVITY, GAMMA -> bendOption(which, value);
				//#if MC >= 10700
				case RENDER_DISTANCE -> o.renderDistanceChunks = Math.max(2, Math.min(32, whole(value)));
				case FRAMERATE -> o.limitFramerate = Math.max(10, Math.min(260, whole(value)));
				//#else
				case RENDER_DISTANCE -> o.renderDistance = step(FAR, o.renderDistance & 3, whole(value));
				case FRAMERATE -> o.limitFramerate = step(FAST, Math.floorMod(o.limitFramerate, 3), whole(value));
				//#endif
				case VSYNC -> {
					o.enableVsync = (Boolean) value;
					Display.setVSyncEnabled(o.enableVsync);
				}
				case PARTICLES -> o.particleSetting = Math.max(0, Math.min(2, whole(value)));
				//#if MC >= 10800
				case CLOUDS -> o.clouds = Math.max(0, Math.min(2, whole(value)));
				case ENTITY_SHADOWS -> o.entityShadows = (Boolean) value;
				//#else
				case CLOUDS -> o.clouds = whole(value) > 0;
				//#endif
				case SMOOTH_LIGHTING -> {
					o.ambientOcclusion = (Boolean) value ? 2 : 0;
					mc().renderGlobal.loadRenderers();
				}
				case VIEW_BOBBING -> o.viewBobbing = (Boolean) value;
				case GRAPHICS -> {
					if (whole(value) > 1) return;
					o.fancyGraphics = whole(value) == 1;
					mc().renderGlobal.loadRenderers();
				}
				default -> {
					return;
				}
			}
			o.saveOptions();
		} catch (Throwable ignored) {
			// not a value it takes
		}
	}

	@Override
	public void bendOption(Opt which, Object value) {
		GameSettings o = mc().gameSettings;
		float v = ((Number) value).floatValue();
		switch (which) {
			//#if MC >= 10800
			case FOV -> o.fovSetting = v;
			//#else
			case FOV -> {
				fov(o);
				o.fovSetting = sinceFov ? v : (v - 70f) / 40f;
			}
			//#endif
			case SENSITIVITY -> o.mouseSensitivity = v;
			case GAMMA -> o.gammaSetting = v;
			default -> {
				// nothing else is ever bent
			}
		}
	}
}
