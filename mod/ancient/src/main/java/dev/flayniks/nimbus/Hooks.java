package dev.flayniks.nimbus;

import org.lwjgl.input.Keyboard;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.AbstractClientPlayer;
import net.minecraft.client.gui.GuiIngameMenu;
import net.minecraft.client.gui.GuiMainMenu;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.inventory.GuiContainerCreative;
import net.minecraft.client.gui.inventory.GuiInventory;
import net.minecraft.client.renderer.tileentity.TileEntityRendererDispatcher;
import net.minecraft.util.math.RayTraceResult;
import net.minecraftforge.client.MinecraftForgeClient;
import org.lwjgl.input.Mouse;
import org.lwjgl.opengl.GL11;
//#if MC >= 10800
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.network.NetworkPlayerInfo;
import net.minecraft.client.settings.GameSettings;
import net.minecraft.entity.player.EnumPlayerModelParts;
import net.minecraft.network.play.client.CPacketClientSettings;
import net.minecraft.util.math.BlockPos;
//#else
import net.minecraft.block.Block;
//#endif
//#if MC >= 10700
import net.minecraft.util.text.ITextComponent;
import net.minecraft.util.text.TextComponentString;
//#endif

/** What the game calls, from the places the Weaver put these in. None of them may ever throw. */
public final class Hooks {
	private Hooks() {
	}

	private static boolean told;

	private static void oops(Throwable t) {
		if (told) return;
		told = true;
		System.err.println("[Nimbus] Something went wrong:");
		t.printStackTrace();
	}

	private static Minecraft mc() {
		return Minecraft.getMinecraft();
	}

	// ------------------------------------------------------------------ every tick, every frame

	public static void tick() {
		try {
			GameImpl.runLater();
			Progress.tick();
		} catch (Throwable t) {
			oops(t);
		}
	}

	/** The game's own picture while it loads; true when ours is up instead. */
	public static boolean mojang() {
		if (!NimbusArt.LOADING) return false;
		EarlyScreen.start();
		return true;
	}

	public static void started() {
		EarlyScreen.stop();
	}

	//#if MC >= 10700
	public static void loading() {
		if (!NimbusArt.LOADING) return;
		try {
			Splash.frame();
		} catch (Throwable t) {
			oops(t);
		}
	}

	/** Forge has just wiped its loading screen to white, and there it stays until the game's first own picture. */
	public static void loaded() {
		if (!NimbusArt.LOADING) return;
		try {
			Splash.last();
		} catch (Throwable t) {
			oops(t);
		}
	}
	//#endif

	public static void hud() {
		try {
			GuiCanvas c = new GuiCanvas();
			NimbusHud.render(c);
			c.done();
		} catch (Throwable t) {
			oops(t);
		}
	}

	private static long lastKey;

	/** After the game takes something from a list; it's the keyboard's when that has a new event. */
	public static void key() {
		try {
			if (!Keyboard.isCreated()) return;
			long at = Keyboard.getEventNanoseconds();
			if (at == lastKey) return;
			lastKey = at;
			if (Keyboard.getEventKey() == Keyboard.KEY_F8) Clips.key(Keyboard.getEventKeyState());
		} catch (Throwable t) {
			oops(t);
		}
	}

	private static GuiScreen drawing;

	public static void beforeScreen() {
		try {
			drawing = mc().currentScreen;
			if (drawing == null) return;
			GuiCanvas c = new GuiCanvas(true);
			CrazyFx.beforeScreen(c, drawing);
			c.done();
		} catch (Throwable t) {
			oops(t);
		}
	}

	public static void afterScreen() {
		GuiScreen s = drawing;
		if (s == null) return;
		try {
			Minecraft mc = mc();
			int mx = Mouse.getX() * s.width / Math.max(1, mc.displayWidth);
			int my = s.height - Mouse.getY() * s.height / Math.max(1, mc.displayHeight) - 1;
			GuiCanvas on = new GuiCanvas();
			decorate(on, s, mx, my);
			on.done();
			GuiCanvas c = new GuiCanvas();
			CrazyFx.afterScreen(c, s, mx, my);
			NimbusHud.overMenu(c);
			c.done();
		} catch (Throwable t) {
			oops(t);
		}
		drawing = null;
	}

	// ------------------------------------------------------------------ the game's own menus

	private static MenuButtons menu;
	private static GuiScreen bag;
	private static long bagOpened;

	/** Nimbus' buttons for the title screen and the pause menu, or null on any other. */
	static MenuButtons menuOf(GuiScreen s) {
		boolean title = s instanceof GuiMainMenu;
		if (!title && !(s instanceof GuiIngameMenu)) return null;
		if (menu == null || menu.screen != s || menu.width != s.width || menu.height != s.height) menu = title ? MenuButtons.title(s) : MenuButtons.pause(s);
		return menu;
	}

	private static void decorate(GuiCanvas c, GuiScreen s, int mx, int my) {
		long now = System.nanoTime() / 1_000_000L;
		MenuButtons m = menuOf(s);
		if (m != null) {
			if (m.title) NimbusArt.badge(c, now - m.born);
			else NimbusArt.badgeAt(c, 6, 4, now - m.born);
			m.paint(c, mx, my);
		} else if ((s instanceof GuiInventory || s instanceof GuiContainerCreative) && NimbusConfig.on("inventory.watermark", true)) {
			if (bag != s) {
				bag = s;
				bagOpened = now;
			}
			NimbusArt.watermark(c, now - bagOpened);
		}
	}

	/** A mouse event the open screen is about to get; true when it was for one of Nimbus' buttons. */
	public static boolean mouse(Object screen) {
		try {
			if (!Mouse.getEventButtonState() || Mouse.getEventButton() != 0) return false;
			GuiScreen s = (GuiScreen) screen;
			MenuButtons m = menuOf(s);
			if (m == null) return false;
			return m.clicked(Mouse.getEventX() * s.width / mc().displayWidth, s.height - Mouse.getEventY() * s.height / mc().displayHeight - 1);
		} catch (Throwable t) {
			oops(t);
			return false;
		}
	}

	/** Behind the title screen: the Nimbus landscape or your picture; false for the game's own. */
	public static boolean menuBackground() {
		landscape = false;
		try {
			GuiCanvas c = new GuiCanvas();
			landscape = MenuBackground.draw(c);
			c.done();
		} catch (Throwable t) {
			oops(t);
		}
		return landscape;
	}

	private static boolean landscape;

	/** The haze the game lays over its own background, from one colour at the top to another; not over ours. */
	public static void menuFade(Object screen, int x1, int y1, int x2, int y2, int top, int bottom) {
		if (!landscape) GuiCanvas.fade(x1, y1, x2, y2, top, bottom);
	}

	/** The inventory's picture of you shows your own skin, not your player model. */
	public static void dollIn() {
		Cosmetics.doll++;
	}

	public static void dollOut() {
		Cosmetics.doll = Math.max(0, Cosmetics.doll - 1);
	}

	// ------------------------------------------------------------------ what you do with your hands

	public static void attacked(Object hands, Object player, Object target) {
		try {
			CrazyFx.attacked();
			Progress.attacked(target);
		} catch (Throwable t) {
			oops(t);
		}
	}

	private static String breaking;

	//#if MC >= 10800
	public static void breaking(Object hands, Object pos) {
		breaking = null;
		try {
			if (mc().world != null) breaking = nameOf(mc().world.getBlockState((BlockPos) pos));
		} catch (Throwable t) {
			oops(t);
		}
	}

	private static String nameOf(IBlockState s) {
		return String.valueOf(net.minecraft.block.Block.REGISTRY.getNameForObject(s.getBlock()));
	}

	private static BlockPos at;
	private static BlockPos next;
	private static IBlockState before;
	private static IBlockState nextBefore;

	private static boolean room(BlockPos p) {
		return mc().world.getBlockState(p).getBlock().isReplaceable(mc().world, p);
	}

	private static boolean roomBefore;
	private static boolean nextRoom;

	public static void placing() {
		at = null;
		try {
			RayTraceResult hit = mc().objectMouseOver;
			if (!Progress.enabled() || hit == null || hit.getBlockPos() == null || mc().world == null) return;
			BlockPos p = hit.getBlockPos();
			next = p.offset(hit.sideHit);
			before = mc().world.getBlockState(p);
			nextBefore = mc().world.getBlockState(next);
			roomBefore = room(p);
			nextRoom = room(next);
			at = p;
		} catch (Throwable t) {
			oops(t);
		}
	}

	/** A block appeared where there was room for one. Doors opening and the like don't count. */
	public static void placed() {
		if (at == null) return;
		try {
			boolean there = roomBefore && mc().world.getBlockState(at) != before && !room(at);
			if (there || nextRoom && mc().world.getBlockState(next) != nextBefore && !room(next)) Progress.placed();
		} catch (Throwable t) {
			oops(t);
		}
		at = null;
	}
	//#else
	public static void breaking(Object hands, int x, int y, int z) {
		breaking = null;
		try {
			//#if MC >= 10700
			if (mc().world != null) breaking = String.valueOf(Block.REGISTRY.getNameForObject(mc().world.getBlock(x, y, z)));
			//#else
			if (mc().world != null) breaking = nameOf(mc().world.getBlockId(x, y, z));
			//#endif
		} catch (Throwable t) {
			oops(t);
		}
	}

	//#if MC < 10700
	/** Blocks are only numbers here; the names of those that count for something. */
	private static String nameOf(int id) {
		return switch (id) {
			case 0 -> "minecraft:air";
			case 14 -> "minecraft:gold_ore";
			case 15 -> "minecraft:iron_ore";
			case 16 -> "minecraft:coal_ore";
			case 17 -> "minecraft:log";
			case 21 -> "minecraft:lapis_ore";
			case 56 -> "minecraft:diamond_ore";
			case 73, 74 -> "minecraft:redstone_ore";
			case 129 -> "minecraft:emerald_ore";
			case 153 -> "minecraft:quartz_ore";
			default -> "block:" + id;
		};
	}
	//#endif

	private static final int[][] SIDES = {{0, -1, 0}, {0, 1, 0}, {0, 0, -1}, {0, 0, 1}, {-1, 0, 0}, {1, 0, 0}};
	private static int[] at;
	private static int[] next;
	private static Block before;
	private static Block nextBefore;
	private static boolean roomBefore;
	private static boolean nextRoom;

	private static Block block(int[] p) {
		//#if MC >= 10700
		return mc().world.getBlock(p[0], p[1], p[2]);
		//#else
		return Block.blocksList[mc().world.getBlockId(p[0], p[1], p[2])];
		//#endif
	}

	private static boolean room(int[] p) {
		//#if MC >= 10700
		return block(p).getMaterial().isReplaceable();
		//#else
		return block(p) == null || block(p).blockMaterial.isReplaceable();
		//#endif
	}

	public static void placing() {
		at = null;
		try {
			RayTraceResult hit = mc().objectMouseOver;
			if (!Progress.enabled() || hit == null || hit.entityHit != null || mc().world == null) return;
			int[] p = {hit.blockX, hit.blockY, hit.blockZ};
			int[] d = SIDES[hit.sideHit];
			next = new int[] {p[0] + d[0], p[1] + d[1], p[2] + d[2]};
			before = block(p);
			nextBefore = block(next);
			roomBefore = room(p);
			nextRoom = room(next);
			at = p;
		} catch (Throwable t) {
			oops(t);
		}
	}

	/** A block appeared where there was room for one. Doors opening and the like don't count. */
	public static void placed() {
		if (at == null) return;
		try {
			boolean there = roomBefore && block(at) != before && !room(at);
			if (there || nextRoom && block(next) != nextBefore && !room(next)) Progress.placed();
		} catch (Throwable t) {
			oops(t);
		}
		at = null;
	}
	//#endif

	public static boolean broke(boolean gone) {
		try {
			if (gone && breaking != null && !breaking.endsWith(":air")) Progress.broke(breaking);
		} catch (Throwable t) {
			oops(t);
		}
		breaking = null;
		return gone;
	}

	// ------------------------------------------------------------------ names

	/** The sixteen chat colours. */
	private static final int[] CHAT = {0x000000, 0x0000AA, 0x00AA00, 0x00AAAA, 0xAA0000, 0xAA00AA, 0xFFAA00, 0xAAAAAA, 0x555555, 0x5555FF, 0x55FF55, 0x55FFFF, 0xFF5555, 0xFF55FF, 0xFFFF55, 0xFFFFFF};
	private static String cloud;

	/** The badge in the nearest of them. */
	private static String cloud() {
		if (cloud == null) {
			int best = 15;
			int off = Integer.MAX_VALUE;
			for (int i = 0; i < 16; i++) {
				int r = (CHAT[i] >> 16 & 255) - (Badge.COLOUR >> 16 & 255);
				int g = (CHAT[i] >> 8 & 255) - (Badge.COLOUR >> 8 & 255);
				int b = (CHAT[i] & 255) - (Badge.COLOUR & 255);
				int d = r * r + g * g + b * b;
				if (d < off) {
					off = d;
					best = i;
				}
			}
			cloud = "\u00a7" + Integer.toHexString(best) + Badge.CLOUD + "\u00a7r";
		}
		return cloud;
	}

	/** Whose name is being asked for; the singleplayer server asks too, on a thread of its own. */
	private static final ThreadLocal<Object> NAMING = new ThreadLocal<>();

	public static void naming(Object player) {
		NAMING.set(player);
	}

	/**
	 * The name above a player's head. Only players in this game's own world get the badge: the singleplayer server's
	 * copies don't, so chat and death messages stay as they are.
	 */
	public static Object displayName(Object name) {
		Object player = NAMING.get();
		try {
			if (name == null || !(player instanceof AbstractClientPlayer)) return name;
			AbstractClientPlayer p = (AbstractClientPlayer) player;
			if (!Badge.wears(Game.it().uuid(p), p.getName())) return name;
			//#if MC < 10700
			return cloud() + name;
			//#else
			ITextComponent out = new TextComponentString(cloud());
			out.appendSibling((ITextComponent) name);
			return out;
			//#endif
		} catch (Throwable t) {
			oops(t);
			return name;
		}
	}

	//#if MC >= 10800
	private static NetworkPlayerInfo listing;

	public static void listing(Object list, Object info) {
		listing = (NetworkPlayerInfo) info;
	}

	/** The same badge in the player list (Tab). */
	public static Object tabName(Object name) {
		try {
			return name != null && Badge.wears(Badge.profileId(listing.getGameProfile()), null) ? cloud() + name : name;
		} catch (Throwable t) {
			oops(t);
			return name;
		}
	}
	//#else
	/** Who the names in the list belong to: it has nothing but names, so it's whoever has been near you. */
	private static final java.util.Map<String, java.util.UUID> MET = new java.util.HashMap<>();
	private static Object metIn;

	private static java.util.UUID whose(String name) {
		if (metIn != mc().getConnection() || MET.size() > 1000) {
			metIn = mc().getConnection();
			MET.clear();
		}
		java.util.UUID known = MET.get(name);
		if (known != null || mc().world == null) return known;
		for (Object p : mc().world.playerEntities) MET.put(((AbstractClientPlayer) p).getName(), Game.it().uuid(p));
		return MET.get(name);
	}

	//#if MC < 10700
	private static java.lang.reflect.Method inTeam;

	/** 1.6.1 has the same with another kind of team. */
	private static String inTeam(Object team, String name) {
		try {
			if (inTeam == null)
				for (java.lang.reflect.Method m : net.minecraft.scoreboard.ScorePlayerTeam.class.getMethods()) if (m.getName().equals("func_96667_a")) inTeam = m;
			return (String) inTeam.invoke(null, team, name);
		} catch (Exception e) {
			return name;
		}
	}
	//#endif

	/** The same badge in the player list (Tab), which writes everyone's name with this. */
	public static String tabName(Object team, String name) {
		//#if MC >= 10700
		String full = net.minecraft.scoreboard.ScorePlayerTeam.formatPlayerName((net.minecraft.scoreboard.Team) team, name);
		//#else
		String full = inTeam(team, name);
		//#endif
		try {
			return name != null && Badge.wears(whose(name), name) ? cloud() + full : full;
		} catch (Throwable t) {
			oops(t);
			return full;
		}
	}
	//#endif

	// ------------------------------------------------------------------ player models and cosmetics

	private static final CosmeticMesh MESH = new CosmeticMesh();

	private static float partial;

	public static void drawing(Object renderer, Object viewer, Object camera, float pt) {
		partial = pt;
	}

	/** Everything alive has been drawn. */
	public static void entities() {
		float pt = partial;
		try {
			// Forge goes round twice, the second time for see-through things
			if (MinecraftForgeClient.getRenderPass() > 0) return;
			CosmeticMesh mesh = MESH;
			mesh.clear();
			boolean firstPerson = mc().gameSettings.thirdPersonView == 0;
			Cosmetics.collectAll(TileEntityRendererDispatcher.staticPlayerX, TileEntityRendererDispatcher.staticPlayerY, TileEntityRendererDispatcher.staticPlayerZ, pt, firstPerson, mesh);
			CosmeticsDraw.draw(mesh, pt);
		} catch (Throwable t) {
			oops(t);
		}
	}

	/** A player wearing a player model isn't drawn (their model is, by Cosmetics): the body and all on it shrink to nothing. */
	public static void shrink(Object renderer, Object player) {
		try {
			if (Cosmetics.hidesVanilla(player)) GL11.glScalef(1e-4f, 1e-4f, 1e-4f);
		} catch (Throwable t) {
			oops(t);
		}
	}

	//#if MC >= 10800
	/**
	 * While you wear a player model with powers, the skin layers the server hears about carry its form, face and power
	 * instead (see ModelState), so every player sees them; true when that's been sent.
	 */
	public static boolean sendSettings() {
		try {
			Minecraft mc = mc();
			if (mc.player == null) return false;
			GameSettings o = mc.gameSettings;
			int real = 0;
			for (Object part : o.getModelParts()) real |= ((EnumPlayerModelParts) part).getPartMask();
			int bits = ModelState.layers(real);
			if (bits == real) return false;
			//#if MC >= 10900
			mc.player.connection.sendPacket(new CPacketClientSettings(o.language, o.renderDistanceChunks, o.chatVisibility, o.chatColours, bits, o.mainHand));
			//#else
			mc.player.connection.sendPacket(new CPacketClientSettings(o.language, o.renderDistanceChunks, o.chatVisibility, o.chatColours, bits));
			//#endif
			return true;
		} catch (Throwable t) {
			oops(t);
			return false;
		}
	}
	//#endif
}
