package dev.flayniks.nimbus;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Nimbus' in-game wardrobe: pick a skin, arm model and cape and wear them without leaving the game,
 * or search for new skins by keyword or player name.
 */
final class SkinsPage extends Win {
	private static ExecutorService worker(String name) {
		return Executors.newSingleThreadExecutor((r) -> {
			Thread t = new Thread(r, name);
			t.setDaemon(true);
			return t;
		});
	}

	private static final ExecutorService IO = worker("Nimbus skins");
	// searches get their own thread so an upload or a folder check never holds them up
	private static final ExecutorService SEARCH = worker("Nimbus skin search");

	private static final int TILE_W = 46;
	private static final int TILE_H = 76;

	private enum Kind { CURRENT, WARDROBE, FOUND, PLAYER }

	private static final class Tile {
		final Kind kind;
		final String name;
		final String wardrobeId;
		final byte[] png;
		final Png image;
		final boolean slim;
		final String key;

		Tile(Kind kind, String name, String wardrobeId, byte[] png, Png image, boolean slim) {
			this.kind = kind;
			this.name = name;
			this.wardrobeId = wardrobeId;
			this.png = png;
			this.image = image;
			this.slim = slim;
			this.key = kind == Kind.WARDROBE ? "w:" + wardrobeId : kind + ":" + java.util.Arrays.hashCode(png) + ":" + name;
		}

		boolean found() {
			return kind == Kind.FOUND || kind == Kind.PLAYER;
		}
	}

	private final Wardrobe wardrobe;
	private final String token;
	private final ConcurrentLinkedQueue<Runnable> inbox = new ConcurrentLinkedQueue<>();

	private SkinApi.Profile profile;
	private byte[] currentPng;
	private Png currentImage;
	private Map<String, Png> capeImages = new HashMap<>();
	private String wornId;
	private List<Wardrobe.Entry> entries = new ArrayList<>();
	private final List<Tile> tiles = new ArrayList<>();

	// searching
	private String query = "";
	private long typedAt;
	private String searched = "";
	private final List<Tile> found = new ArrayList<>();
	private String next;
	private boolean searching;
	private String searchError;
	private int searchGen;

	private Tile chosen;
	private boolean slim;
	private int cape = -1;
	private boolean back;
	/** A tile to scroll to once it's laid out, or -1. */
	private int reveal = -1;
	private boolean loading = true;
	private boolean busy;
	private boolean picking;
	private String status = "Loading your skin";
	private int statusColor = Ui.MUTED;
	private boolean statusDots = true;
	private long changedAt;
	private long lastPoll;
	private boolean polling;

	// layout, worked out in init()
	private int stageX2;
	private int stageY2;
	private int gridX;
	private int gridY;
	private Btn arms;
	private Btn capeBack;
	private Btn capeNext;
	private Btn wear;
	private Btn turn;
	private Btn addBtn;

	SkinsPage(Object parent) {
		super(parent);
		this.wardrobe = new Wardrobe(Game.it().dir().resolve("nimbus-skins"));
		this.token = Game.it().token();
		reload(null, null);
	}

	@Override
	Tab tab() {
		return Tab.SKINS;
	}

	private boolean searchMode() {
		return !query.isEmpty();
	}

	// ------------------------------------------------------------------ data

	private void reload(String selectId, String doneMessage) {
		loading = true;
		IO.execute(() -> {
			wardrobe.importLoose();
			List<Wardrobe.Entry> list = wardrobe.list();
			SkinApi.Profile p = null;
			byte[] cur = null;
			Png curImg = null;
			Map<String, Png> capes = new HashMap<>();
			String error = null;
			try {
				p = SkinApi.profile(token);
				if (p.skinUrl != null && !p.skinUrl.isEmpty()) {
					cur = SkinApi.download(p.skinUrl);
					curImg = Png.read(cur);
				}
				for (SkinApi.Cape c : p.capes) {
					try {
						capes.put(c.id, Png.read(SkinApi.download(c.url)));
					} catch (IOException ignored) {
						// shown without a picture
					}
				}
			} catch (IOException e) {
				error = e.getMessage();
			}
			String worn = p == null ? null : wardrobe.wornId(p.id, p.skinUrl);
			SkinApi.Profile fp = p;
			byte[] fcur = cur;
			Png fimg = curImg;
			String ferr = error;
			inbox.add(() -> {
				profile = fp;
				currentPng = fcur;
				currentImage = fimg;
				capeImages = capes;
				wornId = worn;
				entries = list;
				loading = false;
				cape = fp == null ? -1 : fp.activeCape();
				buildTiles(selectId);
				if (ferr != null) setStatus(ferr, Ui.BAD);
				else if (doneMessage != null) setStatus(doneMessage, Ui.GOOD);
				else if (!searchMode()) setStatus(tiles.isEmpty() ? "Search for skins, or drop PNGs on this window" : "Pick a skin, or search for a new one", Ui.MUTED);
				again();
			});
		});
	}

	/** Re-reads only the wardrobe folder (after adding files). */
	private void refreshWardrobe(String selectId, String message) {
		polling = true;
		IO.execute(() -> {
			String imported = wardrobe.importLoose();
			List<Wardrobe.Entry> list = wardrobe.list();
			String pick = selectId != null ? selectId : imported;
			inbox.add(() -> {
				polling = false;
				boolean changed = list.size() != entries.size() || pick != null;
				entries = list;
				if (!changed) return;
				buildTiles(searchMode() ? null : pick);
				if (message != null) setStatus(message, Ui.GOOD);
				else if (imported != null) setStatus("Added a skin from the wardrobe folder", Ui.GOOD);
				again();
			});
		});
	}

	private void buildTiles(String selectId) {
		tiles.clear();
		if (searchMode()) {
			tiles.addAll(found);
		} else {
			if (profile != null && currentImage != null && wornId == null) {
				tiles.add(new Tile(Kind.CURRENT, "Your current skin", null, currentPng, currentImage, profile.slim));
			}
			for (Wardrobe.Entry e : entries) tiles.add(new Tile(Kind.WARDROBE, e.name, e.id, e.png, e.image, e.slim));
		}
		Tile pick = null;
		String want = selectId != null ? "w:" + selectId : chosen != null ? chosen.key : null;
		for (Tile t : tiles) if (t.key.equals(want)) pick = t;
		if (pick == null && chosen == null && !searchMode()) {
			for (Tile t : tiles) if (isNow(t)) pick = t;
			if (pick == null && !tiles.isEmpty()) pick = tiles.get(0);
		}
		if (pick != null) {
			if (chosen == null || !pick.key.equals(chosen.key) || selectId != null) select(pick);
			else chosen = pick;
			reveal = tiles.indexOf(pick);
		} else if (chosen != null && chosen.kind == Kind.WARDROBE && !searchMode()) {
			// it was deleted in the launcher
			select(tiles.isEmpty() ? null : tiles.get(0));
		}
	}

	private boolean isNow(Tile t) {
		if (profile == null || t == null) return false;
		return switch (t.kind) {
			case CURRENT -> currentImage != null;
			case WARDROBE -> t.wardrobeId.equals(wornId);
			default -> false;
		};
	}

	private void select(Tile t) {
		chosen = t;
		back = false;
		changedAt = millis();
		if (t != null) slim = isNow(t) && profile != null ? profile.slim : t.slim;
	}

	private boolean dirty() {
		if (profile == null || chosen == null) return false;
		return !isNow(chosen) || slim != profile.slim || cape != profile.activeCape();
	}

	private void wear() {
		if (busy || profile == null || chosen == null) return;
		Tile t = chosen;
		boolean skinChange = !isNow(t) || slim != profile.slim;
		boolean capeChange = cape != profile.activeCape();
		if (!skinChange && !capeChange) {
			setStatus("You're already wearing this", Ui.MUTED);
			return;
		}
		busy = true;
		setStatus(skinChange ? "Uploading your skin" : "Changing your cape", Ui.ACCENT_2);
		statusDots = true;
		byte[] png = t.png;
		boolean wantSlim = slim;
		String capeId = cape >= 0 ? profile.capes.get(cape).id : null;
		String knownId = t.wardrobeId;
		boolean fromSearch = t.found();
		String saveName = t.kind == Kind.PLAYER ? t.name + "'s skin" : t.name;
		// a skin that only lives on Mojang's side would be lost once replaced: keep it in the wardrobe
		byte[] keep = null;
		if (skinChange && t.kind != Kind.CURRENT && currentPng != null && wornId == null) keep = currentPng;
		byte[] keepPng = keep;
		boolean keepSlim = profile.slim;
		IO.execute(() -> {
			String error = null;
			String entryId = knownId;
			try {
				if (keepPng != null) wardrobe.add(keepPng, "My old skin", keepSlim);
				// skins from a search are kept too, so you can come back to them
				if (skinChange && fromSearch) entryId = wardrobe.add(png, saveName, wantSlim);
				if (skinChange) {
					SkinApi.Profile p = SkinApi.upload(token, png, wantSlim);
					wardrobe.setWorn(p.id, entryId, p.skinUrl);
					if (entryId != null) wardrobe.setVariant(entryId, wantSlim);
				}
				if (capeChange) SkinApi.setCape(token, capeId);
			} catch (IOException e) {
				error = e.getMessage();
			}
			String ferr = error;
			String fid = entryId;
			inbox.add(() -> {
				busy = false;
				if (ferr != null) {
					setStatus(ferr, Ui.BAD);
					updateButtons();
					return;
				}
				if (fromSearch && skinChange) clearSearch();
				chosen = null;
				reload(fid, "Saved! Everyone sees it next time you join a server");
			});
		});
		updateButtons();
	}

	/** Keeps a search result in the wardrobe without wearing it. */
	private void saveChosen() {
		if (chosen == null || !chosen.found()) return;
		Tile t = chosen;
		String name = t.kind == Kind.PLAYER ? t.name + "'s skin" : t.name;
		boolean wantSlim = slim;
		IO.execute(() -> {
			String error = null;
			boolean already = wardrobe.has(t.png);
			try {
				if (!already) wardrobe.add(t.png, name, wantSlim);
			} catch (IOException e) {
				error = e.getMessage();
			}
			String ferr = error;
			inbox.add(() -> {
				if (ferr != null) setStatus(ferr, Ui.BAD);
				else if (already) setStatus("That one's already in your wardrobe", Ui.MUTED);
				else {
					setStatus("Saved " + name + " to your wardrobe", Ui.GOOD);
					refreshWardrobe(null, null);
				}
			});
		});
	}

	private void addFiles(List<Path> files) {
		IO.execute(() -> {
			String last = null;
			String error = null;
			int added = 0;
			for (Path f : files) {
				try {
					last = wardrobe.addFile(f);
					added++;
				} catch (IOException e) {
					error = e.getMessage();
				}
			}
			String id = last;
			String msg = added == 1 ? "Added to your wardrobe — press Wear to put it on"
				: added > 1 ? "Added " + added + " skins to your wardrobe" : null;
			String ferr = error;
			inbox.add(() -> {
				if (id != null) {
					clearSearch();
					refreshWardrobe(id, msg);
				}
				if (ferr != null && id == null) setStatus(ferr, Ui.BAD);
			});
		});
	}

	@Override
	public void dropped(List<Path> files) {
		List<Path> pngs = new ArrayList<>();
		for (Path f : files) if (f.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".png")) pngs.add(f);
		if (pngs.isEmpty()) setStatus("Drop PNG skin files here", Ui.BAD);
		else addFiles(pngs);
	}

	/** Opens the wardrobe folder in the system file manager. */
	private void openWardrobeFolder() {
		Path dir = wardrobe.dir();
		try {
			java.nio.file.Files.createDirectories(dir);
			String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
			String[] cmd = os.contains("win") ? new String[] {"explorer.exe", dir.toString()}
				: os.contains("mac") ? new String[] {"open", dir.toString()} : new String[] {"xdg-open", dir.toString()};
			new ProcessBuilder(cmd).start();
			setStatus("Copy skin PNGs into the folder that opened — they show up here", Ui.MUTED);
		} catch (IOException e) {
			setStatus("Couldn't open the folder: " + dir, Ui.BAD);
		}
	}

	private void setStatus(String text, int color) {
		status = text == null ? "" : text;
		statusColor = color;
		statusDots = false;
	}

	// ------------------------------------------------------------------ searching

	/** Called every frame: starts a search once typing pauses. */
	private void watchSearch(long now) {
		if (field == null) return;
		String q = field.value().trim();
		if (!q.equals(query)) {
			boolean wasSearching = searchMode();
			query = q;
			typedAt = now;
			if (q.isEmpty()) {
				leaveSearch();
			} else if (!wasSearching) {
				// switch the grid over straight away; results follow
				found.clear();
				next = null;
				searchError = null;
				searched = "";
				toTop();
				buildTiles(null);
				again();
			}
		}
		if (searchMode() && !query.equals(searched) && now - typedAt > 450) runSearch(false);
	}

	private void runSearch(boolean more) {
		String q = query;
		String after = more ? next : null;
		if (more && after == null) return;
		int gen = ++searchGen;
		searching = true;
		searchError = null;
		if (!more) {
			searched = q;
			found.clear();
			next = null;
			toTop();
			buildTiles(null);
			again();
		}
		setStatus("Searching for “" + q + "”", Ui.ACCENT_2);
		statusDots = true;
		SEARCH.execute(() -> {
			List<Tile> out = new ArrayList<>();
			String cursor = null;
			String error = null;
			try {
				SkinApi.Results r = SkinApi.search(q, after);
				for (SkinApi.Found f : r.skins) {
					try {
						out.add(new Tile(f.player ? Kind.PLAYER : Kind.FOUND, f.name, null, f.png, Png.read(f.png), f.slim));
					} catch (IOException ignored) {
						// skip a broken image
					}
				}
				cursor = r.next;
			} catch (IOException e) {
				error = e.getMessage();
			}
			String fcursor = cursor;
			String ferr = error;
			inbox.add(() -> {
				if (gen != searchGen) return;
				searching = false;
				java.util.Set<String> have = new java.util.HashSet<>();
				for (Tile t : found) have.add(t.key);
				for (Tile t : out) if (have.add(t.key)) found.add(t);
				next = fcursor;
				searchError = ferr;
				if (ferr != null) setStatus(ferr, Ui.BAD);
				else if (found.isEmpty()) setStatus("Nothing called “" + q + "” — try another word", Ui.MUTED);
				else if (found.get(0).kind == Kind.PLAYER) setStatus("Found " + found.get(0).name + " and " + (found.size() - 1) + " more. Click one to try it on", Ui.GOOD);
				else setStatus("Found " + found.size() + (next != null ? "+" : "") + (found.size() == 1 && next == null ? " skin. Click it to try it on" : " skins. Click one to try it on"), Ui.GOOD);
				buildTiles(null);
				again();
			});
		});
	}

	private void leaveSearch() {
		searchGen++;
		searching = false;
		found.clear();
		next = null;
		searched = "";
		searchError = null;
		toTop();
		if (chosen != null && chosen.found()) chosen = null;
		buildTiles(null);
		setStatus("Pick a skin, or search for a new one", Ui.MUTED);
		again();
	}

	private void clearSearch() {
		if (field != null) field.value("");
		if (!query.isEmpty()) {
			query = "";
			leaveSearch();
		}
	}

	// ------------------------------------------------------------------ layout

	/** Lays the page out again, keeping the cursor in the search field if it's there. */
	private void again() {
		boolean typing = field != null && field.focused();
		if (typing) refresh();
		else rebuild.run();
	}

	@Override
	protected void init() {
		frame();
		int w = x2 - x1;
		int stageW = Math.max(92, Math.min(124, w / 3));
		stageX2 = x1 + stageW;

		int y = y2 - 20;
		wear = add("Wear", x1, y, stageW, 20, this::wear).kind("wear");
		y -= 21;
		capeBack = add("Previous cape", x1, y, 18, 18, () -> cape(-1)).kind("capeBack");
		capeNext = add("Next cape", stageX2 - 18, y, 18, 18, () -> cape(1)).kind("capeNext");
		y -= 21;
		arms = add("Arms", x1, y, stageW, 18, () -> {
			slim = !slim;
			changedAt = millis();
			updateButtons();
		}).kind("arms");
		stageY2 = y - 4;
		turn = add("Turn round", stageX2 - 20, y1 + 4, 16, 16, () -> {
			back = !back;
			changedAt = millis();
		}).kind("turn");

		gridX = stageX2 + 8;
		addBtn = add("Add", x2 - 54, y1, 54, 18, () -> {
			if (searchMode()) {
				saveChosen();
				return;
			}
			if (picking) return;
			picking = true;
			Game.it().pickSkins((files) -> {
				picking = false;
				if (!files.isEmpty()) addFiles(files);
				updateButtons();
			}, () -> {
				picking = false;
				openWardrobeFolder();
			});
		}).kind("add");
		boolean had = field != null && field.focused();
		field = new Field("Search skins or a player name", query, 40, gridX, y1, x2 - 58 - gridX, 18);
		if (had) field.focus(true);
		if (!query.isEmpty()) add("Clear", x2 - 58 - 16, y1 + 1, 14, 16, this::clearSearch).kind("clear");

		gridY = y1 + 24;
		int room = x2 - gridX;
		int across = Math.max(1, (room + 4) / (TILE_W + 4));
		int tw = (room + 4) / across - 4;
		for (int i = 0; i < tiles.size(); i++) {
			Tile t = tiles.get(i);
			listed(t.name, gridX + i % across * (tw + 4), i / across * (TILE_H + 4), tw, TILE_H, () -> {
				select(t);
				updateButtons();
			}).kind("tile", i, t);
		}
		int rows = (tiles.size() + across - 1) / across;
		list(gridY, y2, Math.max(0, rows * (TILE_H + 4) - 4));
		if (reveal >= 0) show(reveal / across * (TILE_H + 4), TILE_H);
		reveal = -1;
		updateButtons();
	}

	private void cape(int by) {
		if (profile == null || profile.capes.isEmpty()) return;
		int n = profile.capes.size() + 1; // "none" counts too
		cape = Math.floorMod(cape + 1 + by, n) - 1;
		back = true;
		changedAt = millis();
		updateButtons();
	}

	private void updateButtons() {
		if (arms == null) return;
		boolean capes = profile != null && !profile.capes.isEmpty() && !busy;
		arms.label = slim ? "Arms: slim" : "Arms: classic";
		arms.active = chosen != null && !busy;
		capeBack.active = capes;
		capeNext.active = capes;
		wear.active = profile != null && chosen != null && !busy && !loading && dirty();
		wear.label = profile != null && chosen != null && !loading && !dirty() ? "Wearing it" : "Wear";
		turn.active = chosen != null;
		addBtn.label = searchMode() ? "Save" : "Add";
		addBtn.active = searchMode() ? chosen != null && chosen.found() : !picking;
	}

	// ------------------------------------------------------------------ painting

	private static long millis() {
		return System.nanoTime() / 1_000_000L;
	}

	@Override
	protected String help(int mx, int my) {
		StringBuilder dots = new StringBuilder();
		if (statusDots) for (int i = 0; i < age() / 333 % 4; i++) dots.append('.');
		return status + dots;
	}

	@Override
	protected int helpColor() {
		return statusColor;
	}

	@Override
	public void paint(Canvas c, int mx, int my) {
		for (Runnable r; (r = inbox.poll()) != null; ) r.run();
		long now = millis();
		watchSearch(now);
		if (now - lastPoll > 2500 && !loading && !polling && !busy) {
			lastPoll = now;
			refreshWardrobe(null, null);
		}
		// near the end of what was found: get more
		if (searchMode() && next != null && !searching && searchError == null && maxScroll() - scrolledTo() < TILE_H) runSearch(true);
		super.paint(c, mx, my);
	}

	@Override
	protected void body(Canvas c, int mx, int my, long ms) {
		keepFocus();
		long now = millis();
		stage(c, now, ms / 1000f);
		Ui.field(c, field, field.x, field.y, field.x + field.w - (query.isEmpty() ? 0 : 0), field.y + field.h, field.focused() ? "Skin name or player…" : "Search skins or players", "search", ms);

		for (Btn b : buttons) {
			boolean hot = b.hot(mx, my);
			switch (b.kind) {
				case "wear":
					Ui.button(c, b.x, b.y, b.w, b.h, b.label, wear.active || profile == null || chosen == null ? null : "check", true, b.active, hot);
					break;
				case "arms":
					Ui.button(c, b, b.label, false, mx, my);
					break;
				case "capeBack":
					Ui.button(c, b.x, b.y, b.w, b.h, "", "left", false, b.active, hot);
					break;
				case "capeNext":
					Ui.button(c, b.x, b.y, b.w, b.h, "", "right", false, b.active, hot);
					break;
				case "turn":
					Ui.button(c, b.x, b.y, b.w, b.h, "", "turn", false, b.active, hot);
					break;
				case "add":
					Ui.button(c, b.x, b.y, b.w, b.h, b.label, "plus", false, b.active, hot);
					break;
				case "clear":
					Ui.icon(c, "close", b.x + 2, b.y + 4, hot ? Ui.TEXT : Ui.MUTED);
					break;
				default:
			}
		}
		// the cape's name, between its arrows
		Ui.well(c, x1 + 18, capeBack.y, stageX2 - 18, capeBack.y + 18);
		String cn = profile != null && profile.capes.isEmpty() ? "No capes" : cape >= 0 && profile != null && cape < profile.capes.size() ? profile.capes.get(cape).name : "No cape";
		cn = Ui.fit(c, cn, stageX2 - x1 - 42);
		c.text(cn, (x1 + stageX2 - c.textWidth(cn)) / 2, capeBack.y + 5, capeBack.active ? Ui.TEXT : Ui.FAINT, false);

		if (tiles.isEmpty()) empty(c, ms);
		clipList(c);
		try {
			for (Btn b : buttons) if (b.data instanceof Tile && b.hitH() > 0) tile(c, b, mx, my);
		} finally {
			c.unclip();
		}
		tips(c);
	}

	private void empty(Canvas c, long ms) {
		int x = gridX + 2;
		int y = gridY + 6;
		int w = x2 - gridX - 4;
		if (searchMode()) {
			if (searching || !query.equals(searched)) c.text("Searching…", x, y, Ui.MUTED, false);
			else if (searchError != null) Ui.wrap(c, searchError, x, y, w, Ui.BAD);
			else Ui.wrap(c, "No skins called “" + query + "”. Try another word, or a player's name.", x, y, w, Ui.MUTED);
		} else if (loading) {
			c.text("Loading…", x, y, Ui.MUTED, false);
		} else {
			Ui.wrap(c, "No skins yet. Search above, press Add, or drop PNGs on this window.", x, y, w, Ui.MUTED);
		}
	}

	/** You, trying it on, in front of the landscape. */
	private void stage(Canvas c, long now, float t) {
		int w = stageX2 - x1;
		c.rect(x1, y1, stageX2, stageY2, Ui.OUTLINE);
		NimbusArt.scenery(c, x1 + 1, y1 + 1, stageX2 - 1, stageY2 - 1);
		if (chosen == null) return;
		Tile tile = chosen;
		int nameY = stageY2 - 25;
		int scale = Math.max(1, Math.min((nameY - y1 - 12) / 32, (w - 16) / 16));
		int dw = 16 * scale;
		int dh = 32 * scale;
		int dx = x1 + (w - dw) / 2;
		int dy = y1 + 6 + Math.max(0, nameY - y1 - 10 - dh);
		for (int i = 0; i < 3; i++) c.rect(dx + 2 * scale + i * 2, dy + dh - 1 + i, dx + dw - 2 * scale - i * 2, dy + dh + i, 0x50000000);
		float k = NimbusArt.easeOutCubic(NimbusArt.clamp01((now - changedAt) / 260f));
		int lift = Math.round((1 - k) * 6);
		Png capeImg = cape >= 0 && profile != null && cape < profile.capes.size() ? capeImages.get(profile.capes.get(cape).id) : null;
		SkinArt.player(c, tile.image, slim, back, capeImg, dx, dy - lift, scale, k);

		c.rect(x1 + 1, nameY - 1, stageX2 - 1, stageY2 - 1, 0xB0101113);
		String name = Ui.fit(c, tile.kind == Kind.PLAYER ? tile.name + "'s skin" : tile.name, w - 10);
		c.text(name, x1 + (w - c.textWidth(name)) / 2, nameY + 2, Ui.TEXT, true);
		boolean wearing = profile != null && !dirty();
		String tag = wearing ? "Wearing now" : tile.kind == Kind.PLAYER ? "Player's skin" : tile.kind == Kind.FOUND ? "From the gallery" : "Trying it on";
		c.text(tag, x1 + (w - c.textWidth(tag)) / 2, nameY + 13, wearing ? Ui.GOOD : Ui.MUTED, false);
	}

	private void tile(Canvas c, Btn b, int mx, int my) {
		Tile tile = (Tile) b.data;
		boolean hot = b.hot(mx, my);
		boolean on = chosen != null && tile.key.equals(chosen.key);
		int bx2 = b.x + b.w;
		int by2 = b.y + b.h;
		Ui.panel(c, b.x, b.y, bx2, by2, on ? 0xFF000000 | NimbusArt.mix(0x232529, Ui.A1, 0.25f) : hot ? Ui.PANEL_3 : Ui.PANEL, on ? Ui.ACCENT_2 : hot ? Ui.LINE_2 : Ui.LINE);
		boolean tileSlim = isNow(tile) && profile != null ? profile.slim : tile.slim;
		SkinArt.player(c, tile.image, tileSlim, false, null, b.x + (b.w - 32) / 2, by2 - 64 - 5 - (hot && !on ? 1 : 0), 2, 1f);
		if (isNow(tile)) Ui.icon(c, "check", bx2 - 11, b.y + 2, Ui.GOOD);
		// this one is a player's own skin
		if (tile.kind == Kind.PLAYER) Ui.icon(c, "person", b.x + 2, b.y + 2, Ui.ACCENT_2);
	}
}
