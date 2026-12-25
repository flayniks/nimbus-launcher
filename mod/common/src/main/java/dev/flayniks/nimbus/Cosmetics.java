package dev.flayniks.nimbus;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Hats, pets, wings, auras and player models on players. Yours come from the file the launcher writes
 * (-Dnimbus.cosmetics); other players' from the friends service (-Dnimbus.api), asked about the
 * players around you in batches and remembered for a few minutes. Each Minecraft version's hook
 * calls collect() for the players it draws and hands the resulting mesh to CosmeticsDraw.
 */
public final class Cosmetics {
	private Cosmetics() {
	}

	static final String[] SLOTS = {"hat", "pet", "wings", "aura", "model"};
	static final int MODEL = 4;
	private static final float PX = 0.9375f / 16f; // one model pixel, in blocks
	private static final float D2R = (float) (Math.PI / 180);
	private static final long START = System.nanoTime();
	private static final Random RND = new Random();

	/** Other players' cosmetics can be switched off (in the launcher's settings, or here in game). */
	public static boolean showOthers() {
		return NimbusConfig.on("cosmetics.others", true);
	}

	// ------------------------------------------------------------------ what you wear

	private static final String OWN_FILE = System.getProperty("nimbus.cosmetics");
	private static String[] own = new String[SLOTS.length];
	private static long ownChecked;
	private static long ownModified = -1;

	static String[] own() {
		long now = System.currentTimeMillis();
		if (OWN_FILE != null && now - ownChecked > 1000) {
			ownChecked = now;
			try {
				Path f = Paths.get(OWN_FILE);
				long m = Files.exists(f) ? Files.getLastModifiedTime(f).toMillis() : 0;
				if (m != ownModified) {
					ownModified = m;
					own = m == 0 ? new String[SLOTS.length] : worn(Net.json(Net.read(f)).getAsJsonObject());
				}
			} catch (Exception ignored) {
				// keep what we had
			}
		}
		return own;
	}

	private static String[] worn(JsonObject o) {
		String[] out = new String[SLOTS.length];
		for (int i = 0; i < SLOTS.length; i++) {
			JsonElement e = o.get(SLOTS[i]);
			out[i] = e == null || e.isJsonNull() ? null : e.getAsString();
		}
		return out;
	}

	// ------------------------------------------------------------------ what everyone else wears

	private static final String API = System.getProperty("nimbus.api");
	private static final long KEEP_MS = 180_000;

	private static final class Known {
		volatile String[] worn;
		volatile long at;
		volatile boolean wanted = true;
		final String name;

		Known(String name) {
			this.name = name;
		}
	}

	private static final Map<String, Known> KNOWN = new ConcurrentHashMap<>();
	private static volatile Thread fetcher;

	private static String[] others(Object p) {
		if (Net.blank(API)) return null;
		String key = Game.it().uuid(p).toString().replace("-", "");
		Known k = KNOWN.computeIfAbsent(key, (x) -> new Known(Game.it().name(p)));
		if (!k.wanted && System.currentTimeMillis() - k.at > KEEP_MS) k.wanted = true;
		startFetcher();
		return k.worn;
	}

	/**
	 * Whether a player plays with Nimbus: you do, and others do when the Nimbus service knows them
	 * (the same lookup as their cosmetics, so it costs nothing extra). Unknown yet counts as no.
	 */
	public static boolean isNimbus(UUID uuid, String name) {
		try {
			Object self = Game.it().self();
			if (self != null && Game.it().uuid(self).equals(uuid)) return true;
			if (Net.blank(API) || uuid == null) return false;
			String key = uuid.toString().replace("-", "");
			Known k = KNOWN.computeIfAbsent(key, (x) -> new Known(name));
			if (!k.wanted && System.currentTimeMillis() - k.at > KEEP_MS) k.wanted = true;
			startFetcher();
			return k.worn != null;
		} catch (Throwable t) {
			return false;
		}
	}

	private static synchronized void startFetcher() {
		if (fetcher != null && fetcher.isAlive()) return;
		fetcher = new Thread(() -> {
			while (true) {
				try {
					Thread.sleep(1500);
					fetch();
				} catch (InterruptedException e) {
					return;
				} catch (Throwable ignored) {
					// the service is down: try again later
				}
			}
		}, "Nimbus cosmetics");
		fetcher.setDaemon(true);
		fetcher.start();
	}

	private static void fetch() throws Exception {
		List<Map.Entry<String, Known>> ask = new ArrayList<>();
		for (Map.Entry<String, Known> e : KNOWN.entrySet()) if (e.getValue().wanted && ask.size() < 60) ask.add(e);
		if (ask.isEmpty()) return;
		JsonArray players = new JsonArray();
		for (Map.Entry<String, Known> e : ask) {
			JsonObject o = new JsonObject();
			o.addProperty("uuid", e.getKey());
			if (e.getValue().name != null) o.addProperty("name", e.getValue().name);
			players.add(o);
		}
		JsonObject body = new JsonObject();
		body.add("players", players);
		Net.Answer res = Net.post(API.replaceAll("/+$", "") + "/cosmetics/get", body.toString(), 8000);
		if (res.code != 200) return;
		JsonObject found = Net.json(res.text()).getAsJsonObject().getAsJsonObject("cosmetics");
		long now = System.currentTimeMillis();
		for (Map.Entry<String, Known> e : ask) {
			Known k = e.getValue();
			k.worn = found != null && found.has(e.getKey()) ? worn(found.getAsJsonObject(e.getKey())) : null;
			k.at = now;
			k.wanted = false;
		}
	}

	// ------------------------------------------------------------------ per-player effects

	private static final class Particle {
		double x;
		double y;
		double z;
		float vx;
		float vy;
		float vz;
		float g;
		float life;
		float age;
		int c;
		Kind kind;
		float sz;
		float spin;
		boolean solid;
	}

	private record Kind(float sx, float sy, float sz, boolean glow, boolean see, boolean tumble, boolean grow) {
	}

	private static final Map<String, Kind> KINDS = new HashMap<>();

	static {
		KINDS.put("spark", new Kind(0.6f, 0.6f, 0.6f, true, false, false, false));
		KINDS.put("ember", new Kind(0.8f, 0.8f, 0.8f, true, false, false, false));
		KINDS.put("star", new Kind(0.7f, 0.7f, 0.7f, true, false, false, false));
		KINDS.put("heart", new Kind(1.4f, 1.2f, 0.6f, true, false, false, false));
		KINDS.put("note", new Kind(1f, 1.4f, 0.4f, true, false, false, false));
		KINDS.put("snow", new Kind(0.7f, 0.7f, 0.7f, false, false, false, false));
		KINDS.put("drop", new Kind(0.35f, 1.2f, 0.35f, false, false, false, false));
		KINDS.put("confetti", new Kind(1.2f, 0.8f, 0.15f, false, false, true, false));
		KINDS.put("leaf", new Kind(1.2f, 0.25f, 0.8f, false, false, true, false));
		KINDS.put("feather", new Kind(1.6f, 0.25f, 0.6f, false, false, true, false));
		KINDS.put("bubble", new Kind(1.1f, 1.1f, 1.1f, false, true, false, false));
		KINDS.put("smoke", new Kind(1.4f, 1.4f, 1.4f, false, true, false, true));
		KINDS.put("pollen", new Kind(0.4f, 0.4f, 0.4f, false, false, false, false));
	}

	private static final class Live {
		final float phase = RND.nextFloat() * 100;
		final List<Particle> particles = new ArrayList<>();
		final float[] acc = new float[SLOTS.length * 16];
		// the model's form, and the one before it (for the change between)
		String modelId;
		int form;
		int prevForm = -1;
		float formChanged = -99f;
		// a model with a skeleton: one in motion per form, and the bone each effect sits on
		Rig.Motion[] motions;
		int[] fxBones;
		float move;
		float vy;
		float level;
		double petX;
		double petY;
		double petZ;
		float petYaw;
		boolean petPlaced;
		long last;
		long seen;
	}

	private static final Map<UUID, Live> LIVE = new HashMap<>();
	private static long swept;

	// ------------------------------------------------------------------ drawing

	/**
	 * Everything `player` wears, added to `mesh` with positions relative to the camera.
	 * `light` is the packed light at the player.
	 */
	public static void collect(Object player, double camX, double camY, double camZ, float pt, int light, CosmeticMesh mesh) {
		try {
			Game game = Game.it();
			boolean local = player == game.self();
			if (!local && !showOthers()) return;
			if (game.unseen(player)) return;
			String[] worn = local ? own() : others(player);
			if (worn == null) return;
			Map<String, CosmeticModel.Item> items = CosmeticModel.items();
			long now = System.nanoTime();
			Live live = LIVE.computeIfAbsent(game.uuid(player), (u) -> new Live());
			float dt = live.last == 0 ? 0f : Math.min(0.1f, (now - live.last) / 1e9f);
			live.last = now;
			live.seen = now;
			float t = (now - START) / 1e9f + live.phase;

			Avatar a = game.avatar(player, pt);
			double x = lerp(pt, a.xo, a.x);
			double y = lerp(pt, a.yo, a.y);
			double z = lerp(pt, a.zo, a.z);
			float bodyYaw = rotLerp(pt, a.bodyYawO, a.bodyYaw);
			float headYaw = rotLerp(pt, a.headYawO, a.headYaw);
			float pitch = (float) lerp(pt, a.pitchO, a.pitch);
			boolean lying = a.lying();
			boolean crouch = a.crouch;
			float rx = (float) (x - camX);
			float ry = (float) (y - camY);
			float rz = (float) (z - camZ);
			float neck = crouch ? 1.035f : 1.40625f;

			CosmeticModel.Item model = worn.length > MODEL && worn[MODEL] != null ? items.get(worn[MODEL]) : null;
			if (model != null && model.model == null) model = null;
			if (model != null) drawModel(player, a, model, local, live, t, dt, x, y, z, bodyYaw, headYaw, pitch, camX, camY, camZ, light, mesh);
			for (int s = 0; s < 4; s++) {
				CosmeticModel.Item item = worn[s] == null ? null : items.get(worn[s]);
				if (item == null) continue;
				// a model has no head or back for a hat or wings to sit on
				if (model != null && (s == 0 || s == 2)) continue;
				Mat4 m = new Mat4();
				switch (s) {
					case 0 -> { // hat: rides the head
						if (lying) continue;
						m.translate(rx, ry + neck, rz).rotateY(-headYaw * D2R).rotateX(pitch * D2R).scale(PX).translate(0, 8, 0);
					}
					case 1 -> { // pet: follows beside your shoulder
						// (-22, 25, -4) in the body's frame: right of the shoulder and a little behind,
						// far enough out that even the big pets stay clear of your head and arm
						double cos = Math.cos(bodyYaw * D2R);
						double sin = Math.sin(bodyYaw * D2R);
						double tx = x + (-22 * cos + 4 * sin) * PX;
						double ty = y + (lying ? 0.6 : 25 * PX);
						double tz = z + (-22 * sin - 4 * cos) * PX;
						if (!live.petPlaced || Math.abs(live.petX - tx) + Math.abs(live.petY - ty) + Math.abs(live.petZ - tz) > 8) {
							live.petX = tx;
							live.petY = ty;
							live.petZ = tz;
							live.petYaw = bodyYaw;
							live.petPlaced = true;
						}
						float k = 1f - (float) Math.exp(-dt * 5);
						live.petX += (tx - live.petX) * k;
						live.petY += (ty - live.petY) * k;
						live.petZ += (tz - live.petZ) * k;
						live.petYaw = rotLerp(1f - (float) Math.exp(-dt * 4), live.petYaw, bodyYaw);
						m.translate((float) (live.petX - camX), (float) (live.petY - camY), (float) (live.petZ - camZ)).rotateY(-live.petYaw * D2R).scale(PX);
					}
					case 2 -> { // wings: on your back
						if (lying) continue;
						m.translate(rx, ry + neck, rz).rotateY(-bodyYaw * D2R).rotateX(crouch ? 0.5f : 0f).scale(PX).translate(0, -4, -2);
					}
					default -> m.translate(rx, ry, rz).rotateY(-bodyYaw * D2R).scale(PX); // aura: round your feet
				}
				for (CosmeticModel.Part p : item.parts) CosmeticModel.emit(p, m, t, light, mesh);
				emitFx(item, s, m, live, dt, camX, camY, camZ);
			}
			drawParticles(live, dt, t, camX, camY, camZ, light, mesh);
			sweep(now);
		} catch (Throwable ignored) {
			// a cosmetic never takes the game down
		}
	}

	/** A player model, standing in for the player: posed like them, in the state they chose. */
	private static void drawModel(Object player, Avatar a, CosmeticModel.Item item, boolean local, Live live, float t, float dt, double x, double y, double z,
			float bodyYaw, float headYaw, float pitch, double camX, double camY, double camZ, int light, CosmeticMesh mesh) {
		CosmeticModel.State st = local ? ModelState.own() : ModelState.of(player, item.model);
		if (!item.id.equals(live.modelId)) {
			live.modelId = item.id;
			live.form = st.form;
			live.prevForm = -1;
			live.motions = new Rig.Motion[item.model.rigs.length];
			live.fxBones = null;
		} else if (st.form != live.form) {
			live.prevForm = live.form;
			live.formChanged = t;
			live.form = st.form;
		}
		st.prev = live.prevForm;
		st.changed = live.formChanged;
		CosmeticModel.Trans tr = CosmeticModel.transition(st, t);
		if (item.model.rigs.length > 0) {
			drawRig(a, item, live, st, tr, dt, x, y, z, bodyYaw, headYaw, pitch, camX, camY, camZ, light, mesh);
			return;
		}

		CosmeticModel.Pose pose = new CosmeticModel.Pose();
		pose.yaw = -(((headYaw - bodyYaw) % 360 + 540) % 360 - 180);
		pose.pitch = pitch;
		pose.walk = a.walk;
		pose.speed = Math.min(1f, a.walkSpeed);
		pose.attack = a.attack;
		pose.crouch = a.crouch;
		boolean lying = a.lying();
		if (lying) pose.speed = Math.max(pose.speed, 0.3f);

		Mat4 m = new Mat4().translate((float) (x - camX), (float) (y - camY), (float) (z - camZ)).rotateY(-bodyYaw * D2R);
		// swimming and gliding: tipped forward, lying along the way they go
		if (lying) m.translate(0, 0.35f, 0).rotateX(80 * D2R).translate(0, -0.6f, 0);
		if (a.crouch) m.translate(0, -0.12f, 0);
		m.scale(PX);
		for (CosmeticModel.Part p : item.parts) CosmeticModel.emit(p, m, t, light, mesh, pose, st, tr);
		emitFx(item, MODEL, m, live, dt, camX, camY, camZ, st, tr, null);
	}

	/** A model with a skeleton: its clips picked by what the player is doing. */
	private static void drawRig(Avatar a, CosmeticModel.Item item, Live live, CosmeticModel.State st, CosmeticModel.Trans tr, float dt, double x, double y, double z,
			float bodyYaw, float headYaw, float pitch, double camX, double camY, double camZ, int light, CosmeticMesh mesh) {
		int form = Math.min(tr != null ? tr.show : st.form, live.motions.length - 1);
		if (live.motions[form] == null) {
			Rig rig = Rig.get(item.model.rigs[form]);
			if (rig == null) return;
			live.motions[form] = new Rig.Motion(rig);
			live.fxBones = null;
		}
		Rig.Motion motion = live.motions[form];

		// how fast they go, from where they were a tick ago (evened out: other players move in steps)
		double dx = (a.x - a.xo) * 20;
		double dz = (a.z - a.zo) * 20;
		float ease = 1f - (float) Math.exp(-dt * 14);
		live.move += ((float) Math.sqrt(dx * dx + dz * dz) - live.move) * ease;
		live.vy += ((float) (a.y - a.yo) * 20 - live.vy) * (1f - (float) Math.exp(-dt * 30));
		float yaw = bodyYaw * D2R;
		Rig.State s = new Rig.State();
		s.move = live.move;
		s.back = -Math.sin(yaw) * dx + Math.cos(yaw) * dz < -0.35 * live.move;
		s.vy = live.vy;
		s.sleep = a.sleep;
		s.glide = a.glide || a.spin;
		s.swim = a.swim;
		s.sit = a.sit;
		s.crouch = a.crouch;
		if (a.climb) s.move = Math.max(s.move, Math.abs(s.vy));
		s.air = !a.ground && !a.climb && !a.water;
		// flying in creative, not falling: they stand on the air
		live.level = s.air && Math.abs(a.y - a.yo) < 0.02 ? live.level + dt : 0;
		if (live.level > 0.25f) {
			s.air = false;
			s.move *= 0.3f;
		}
		s.attack = a.attack;
		s.hurt = a.hurt;
		if (!s.sleep) {
			s.yaw = -(((headYaw - bodyYaw) % 360 + 540) % 360 - 180);
			// swimming and gliding, the whole body points where they look
			s.pitch = s.swim || s.glide ? 0 : pitch;
		}
		motion.step(s, dt);
		motion.deform();

		Mat4 m = new Mat4().translate((float) (x - camX), (float) (y - camY), (float) (z - camZ));
		float turn = -yaw;
		if (s.sleep) {
			// lying along the bed, head on the pillow
			float[] lying = motion.rig.lying();
			if (a.bed) turn = (float) Math.atan2(a.bedX, a.bedZ) + (lying[1] < 0 ? (float) Math.PI : 0);
			m.rotateY(turn).scale(PX).translate(0, 0, -lying[0] - 8 * lying[1]);
		} else {
			m.rotateY(turn);
			if (s.swim || s.glide) m.translate(0, 0.5f, 0).rotateX(pitch * D2R).translate(0, -0.5f, 0);
			// seats are made for a player's long legs
			if (s.sit) m.translate(0, 0.55f, 0);
			m.scale(PX);
		}
		Mat4 at = m;
		if (tr != null) at = new Mat4(m).translate(tr.dx, 0, tr.dz).scale(tr.scale);
		motion.emit(at, st, tr, light, mesh);

		if (live.fxBones == null) {
			live.fxBones = new int[item.fx.length];
			for (int i = 0; i < item.fx.length; i++) {
				CosmeticModel.Fx fx = item.fx[i];
				live.fxBones[i] = fx.body ? motion.rig.boneAt(fx.at[0], fx.at[1], fx.at[2]) : -1;
			}
		}
		emitFx(item, MODEL, m, live, dt, camX, camY, camZ, st, tr, motion);
	}

	/** The model a player wears (drawn instead of them), if any. */
	static CosmeticModel.Item modelOf(Object p) {
		try {
			boolean local = p == Game.it().self();
			if (!local && !showOthers()) return null;
			String[] worn = local ? own() : others(p);
			if (worn == null || worn.length <= MODEL || worn[MODEL] == null) return null;
			CosmeticModel.Item it = CosmeticModel.items().get(worn[MODEL]);
			return it != null && it.model != null ? it : null;
		} catch (Throwable t) {
			return null;
		}
	}

	/** The inventory screen's picture of you is drawing (it shows your own skin, not the model). */
	public static int doll;

	/** Whether Minecraft should leave this player out: a model is drawn in their place. */
	public static boolean hidesVanilla(Object entity) {
		if (doll > 0 || !Game.it().isPlayer(entity) || Game.it().unseen(entity)) return false;
		return modelOf(entity) != null;
	}

	/** How high a player's model stands, in blocks (0 without one): their name goes above it. */
	public static double modelTop(Object entity) {
		if (!Game.it().isPlayer(entity)) return 0;
		CosmeticModel.Item it = modelOf(entity);
		if (it == null) return 0;
		int form = entity == Game.it().self() ? ModelState.form() : ModelState.of(entity, it.model).form;
		return it.model.height(form) * PX;
	}

	/** Every player in the world (for the versions whose hook runs once per frame). */
	public static void collectAll(double camX, double camY, double camZ, float pt, boolean firstPerson, CosmeticMesh mesh) {
		Game game = Game.it();
		if (game.world() == null) return;
		Object self = game.self();
		for (Object p : game.players()) {
			if (p == self && firstPerson) continue;
			Avatar a = game.avatar(p, pt);
			double dx = a.x - camX;
			double dy = a.y - camY;
			double dz = a.z - camZ;
			if (dx * dx + dy * dy + dz * dz > 96 * 96) continue;
			int light = CosmeticMesh.FULL_BRIGHT;
			try {
				light = game.light(p, pt);
			} catch (Throwable ignored) {
				// full bright then
			}
			collect(p, camX, camY, camZ, pt, light, mesh);
		}
	}

	private static void emitFx(CosmeticModel.Item item, int slot, Mat4 m, Live live, float dt, double camX, double camY, double camZ) {
		emitFx(item, slot, m, live, dt, camX, camY, camZ, null, null, null);
	}

	private static void emitFx(CosmeticModel.Item item, int slot, Mat4 whole, Live live, float dt, double camX, double camY, double camZ, CosmeticModel.State st, CosmeticModel.Trans tr, Rig.Motion motion) {
		if (dt <= 0f) return;
		V3 p = new V3();
		V3 v = new V3();
		for (int i = 0; i < item.fx.length && i < 16; i++) {
			CosmeticModel.Fx fx = item.fx[i];
			if (!CosmeticModel.shows(fx.wf, fx.we, fx.wp, st, tr)) continue;
			int a = slot * 16 + i;
			live.acc[a] += dt * fx.rate;
			if (live.acc[a] < 1f) continue;
			Mat4 m = fx.body && motion != null ? new Mat4(whole).mul(motion.bone(live.fxBones[i])) : whole;
			while (live.acc[a] >= 1f && live.particles.size() < 220) {
				live.acc[a] -= 1f;
				float dx = RND.nextFloat() * 2 - 1;
				float dy = RND.nextFloat() * 2 - 1;
				float dz = RND.nextFloat() * 2 - 1;
				float len = (float) Math.sqrt(dx * dx + dy * dy + dz * dz) + 1e-4f;
				dx /= len;
				dy /= len;
				dz /= len;
				p.set(fx.at[0], fx.at[1], fx.at[2]);
				v.set(fx.v[0], fx.v[1], fx.v[2]);
				if (fx.sp < 0) {
					p.add(dx * -fx.sp, dy * -fx.sp, dz * -fx.sp);
					v.add(dx * fx.sp * 1.3f, dy * fx.sp * 1.3f, dz * fx.sp * 1.3f);
				} else {
					float r = fx.sp * RND.nextFloat();
					v.add(dx * r, dy * r, dz * r);
					p.add(dx * 0.5f, dy * 0.5f, dz * 0.5f);
				}
				m.transformPosition(p);
				m.transformDirection(v);
				Particle q = new Particle();
				q.x = p.x + camX;
				q.y = p.y + camY;
				q.z = p.z + camZ;
				q.vx = v.x;
				q.vy = v.y;
				q.vz = v.z;
				q.g = fx.g * PX;
				q.life = fx.life * (0.6f + 0.4f * RND.nextFloat());
				q.c = fx.c[RND.nextInt(fx.c.length)];
				q.kind = KINDS.getOrDefault(fx.k, KINDS.get("spark"));
				q.sz = fx.sz;
				q.spin = RND.nextFloat() * 6;
				q.solid = fx.solid;
				live.particles.add(q);
			}
		}
	}

	private static void drawParticles(Live live, float dt, float t, double camX, double camY, double camZ, int light, CosmeticMesh mesh) {
		Mat4 m = new Mat4();
		Iterator<Particle> it = live.particles.iterator();
		while (it.hasNext()) {
			Particle q = it.next();
			q.age += dt;
			if (q.age >= q.life) {
				it.remove();
				continue;
			}
			q.vy += q.g * dt;
			q.x += q.vx * dt;
			q.y += q.vy * dt;
			q.z += q.vz * dt;
			float k = q.age / q.life;
			float shrink = q.kind.grow() ? 1 + k * 1.2f : 1 - k * k;
			boolean glow = q.kind.glow() && !q.solid;
			int c = q.c;
			if (glow) {
				float f = 1 - k * 0.6f;
				c = (Math.round(((c >> 16) & 255) * f) << 16) | (Math.round(((c >> 8) & 255) * f) << 8) | Math.round((c & 255) * f);
			}
			int argb = (q.kind.see() ? 0x8C000000 : 0xFF000000) | (c & 0xFFFFFF);
			m.identity().translate((float) (q.x - camX), (float) (q.y - camY), (float) (q.z - camZ)).rotateY(t * 2 + q.spin);
			if (q.kind.tumble()) m.rotateX(t * 3 + q.spin);
			m.scale(q.kind.sx() * q.sz * PX * shrink, q.kind.sy() * q.sz * PX * shrink, q.kind.sz() * q.sz * PX * shrink).translate(-0.5f, -0.5f, -0.5f);
			cube(m, argb, glow ? CosmeticMesh.FULL_BRIGHT : light, glow ? CosmeticMesh.GLOW : q.kind.see() ? CosmeticMesh.SEE : CosmeticMesh.SOLID, mesh);
		}
	}

	private static void cube(Mat4 m, int argb, int light, int batch, CosmeticMesh mesh) {
		V3 v = new V3();
		V3 n = new V3();
		for (int f = 0; f < 6; f++) {
			m.transformDirection(n.set(CosmeticModel.NORMALS[f][0], CosmeticModel.NORMALS[f][1], CosmeticModel.NORMALS[f][2])).normalize();
			float[] c = CosmeticModel.CORNERS[f];
			for (int k = 0; k < 4; k++) {
				m.transformPosition(v.set(c[k * 3], c[k * 3 + 1], c[k * 3 + 2]));
				mesh.vertex(batch, v.x, v.y, v.z, argb, light, n.x, n.y, n.z);
			}
		}
	}

	/** Forgets players that haven't been drawn for a while. */
	private static void sweep(long now) {
		if (now - swept < 5_000_000_000L) return;
		swept = now;
		LIVE.values().removeIf((l) -> now - l.seen > 30_000_000_000L);
	}

	private static double lerp(float k, double a, double b) {
		return a + (b - a) * k;
	}

	private static float rotLerp(float k, float a, float b) {
		float d = ((b - a) % 360 + 540) % 360 - 180;
		return a + d * k;
	}
}
