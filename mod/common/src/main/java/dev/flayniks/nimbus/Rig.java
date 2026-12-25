package dev.flayniks.nimbus;

import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.HashMap;
import java.util.Map;
import java.util.zip.GZIPInputStream;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Player models with real skeletons: reads the .rig files tools/cosmetics/rigs makes
 * (assets/nimbus/rigs) and moves them. The launcher does the same sums in src/renderer/js/rig.js, so
 * a model looks the same in both. Units are pixels, 1/16 of a block.
 */
final class Rig {
	private static final int LOCAL = 10; // tx ty tz, qx qy qz qw, sx sy sz per bone
	private static final float FADE = 0.16f; // seconds from one clip to the next

	static final class Clip {
		String name;
		float dur;
		int frames;
		boolean loop;
		float speed; // blocks a second its steps cover (0: it doesn't walk)
		float[] data;
	}

	/** Some of the triangles: shown in a form, with a face, with the power on or off (-1: always). */
	static final class Group {
		int start;
		int count;
		int form;
		int face;
		int power;
		int flags;
		int alpha;
	}

	int bones;
	int vertices;
	int head;
	int[] parent;
	boolean[] upper;
	float[] inv;
	Group[] groups;
	float[] pos;
	float[] nor;
	int[] rgb;
	int[] joint;
	float[] weight;
	int[] tri;
	final Map<String, Clip> clips = new HashMap<>();
	/** The middle of the sleeping model, front to back, and whether its head is at the back. */
	private float[] lying;

	private static final Map<String, Rig> LOADED = new HashMap<>();

	/** A rig by name, read the first time it's asked for; null if there's none. */
	static synchronized Rig get(String name) {
		if (LOADED.containsKey(name)) return LOADED.get(name);
		Rig r = null;
		try (InputStream in = Rig.class.getResourceAsStream("/assets/nimbus/rigs/" + name + ".rig")) {
			if (in != null) r = new Rig(ByteBuffer.wrap(new GZIPInputStream(in).readAllBytes()).order(ByteOrder.LITTLE_ENDIAN));
		} catch (Exception ignored) {
			// not drawn then
		}
		LOADED.put(name, r);
		return r;
	}

	private Rig(ByteBuffer d) {
		if (d.get() != 'N' || d.get() != 'R' || d.get() != 'G' || d.get() != '1') throw new IllegalArgumentException("not a rig");
		bones = d.get() & 255;
		int nc = d.get() & 255;
		int ng = d.get() & 255;
		head = d.get() & 255;
		if (head == 255) head = -1;
		vertices = d.getInt();
		int nt = d.getInt();
		d.getFloat(); // the height it was made for
		parent = new int[bones];
		upper = new boolean[bones];
		inv = new float[bones * 12];
		for (int b = 0; b < bones; b++) {
			int p = d.get() & 255;
			parent[b] = p == 255 ? -1 : p;
			upper[b] = (d.get() & 1) == 1;
			for (int k = 0; k < 12; k++) inv[b * 12 + k] = d.getFloat();
		}
		groups = new Group[ng];
		for (int g = 0; g < ng; g++) {
			Group x = new Group();
			x.start = d.getInt();
			x.count = d.getInt();
			x.form = d.get();
			x.face = d.get();
			x.power = d.get();
			x.flags = d.get() & 255;
			x.alpha = d.get() & 255;
			groups[g] = x;
		}
		int n = vertices * 3;
		pos = new float[n];
		nor = new float[n];
		rgb = new int[vertices];
		joint = new int[n];
		weight = new float[n];
		for (int i = 0; i < n; i++) pos[i] = d.getShort() / 256f;
		for (int i = 0; i < n; i++) nor[i] = d.get() / 127f;
		for (int i = 0; i < vertices; i++) rgb[i] = 0xFF000000 | (d.get() & 255) << 16 | (d.get() & 255) << 8 | (d.get() & 255);
		for (int i = 0; i < n; i++) joint[i] = d.get() & 255;
		for (int i = 0; i < vertices; i++) {
			weight[i * 3] = (d.get() & 255) / 255f;
			weight[i * 3 + 1] = (d.get() & 255) / 255f;
			weight[i * 3 + 2] = Math.max(0, 1 - weight[i * 3] - weight[i * 3 + 1]);
		}
		tri = new int[nt * 3];
		for (int i = 0; i < tri.length; i++) tri[i] = d.getShort() & 0xFFFF;
		for (int c = 0; c < nc; c++) {
			Clip x = new Clip();
			StringBuilder name = new StringBuilder();
			for (int k = d.get() & 255; k > 0; k--) name.append((char) (d.get() & 255));
			x.name = name.toString();
			x.dur = d.getFloat();
			x.frames = d.getShort() & 0xFFFF;
			x.loop = d.get() == 1;
			x.speed = d.getFloat();
			x.data = new float[x.frames * bones * LOCAL];
			for (int b = 0; b < bones; b++) {
				int mask = d.get();
				track(d, x, b, (mask & 1) != 0, 3, 4, 32767f);
				track(d, x, b, (mask & 2) != 0, 0, 3, 256f);
				track(d, x, b, (mask & 4) != 0, 7, 3, 4096f);
			}
			clips.put(x.name, x);
		}
	}

	private void track(ByteBuffer d, Clip c, int bone, boolean moves, int at, int size, float div) {
		for (int f = 0; f < (moves ? c.frames : 1); f++) {
			for (int k = 0; k < size; k++) c.data[(f * bones + bone) * LOCAL + at + k] = d.getShort() / div;
		}
		if (moves) return;
		int from = bone * LOCAL + at;
		for (int f = 1; f < c.frames; f++) System.arraycopy(c.data, from, c.data, (f * bones + bone) * LOCAL + at, size);
	}

	/** What a model without some clip plays instead. */
	private static String instead(String name) {
		return switch (name) {
			case "sneakwalk", "run" -> "walk";
			case "jump", "glide" -> "fall";
			case "swim" -> "run";
			case "sneak", "walk", "fall", "sit", "sleep" -> "idle";
			default -> null;
		};
	}

	Clip clip(String name) {
		for (String n = name; n != null; n = instead(n)) if (clips.containsKey(n)) return clips.get(n);
		return clips.values().iterator().next();
	}

	/** The bone that moves the skin nearest to a point of the resting model (what a spark or a flame sits on). */
	int boneAt(float x, float y, float z) {
		float best = 1e9f;
		int bone = 0;
		for (int i = 0; i < vertices * 3; i += 3) {
			float dx = pos[i] - x;
			float dy = pos[i + 1] - y;
			float dz = pos[i + 2] - z;
			float d = dx * dx + dy * dy + dz * dz;
			if (d < best) {
				best = d;
				bone = joint[i];
			}
		}
		return bone;
	}

	/** {the middle of the sleeping model front to back, 1 if its head points forward or -1}. */
	float[] lying() {
		if (lying == null) {
			Motion m = new Motion(this);
			State s = new State();
			s.sleep = true;
			m.step(s, 0.01f);
			m.deform();
			float lo = 1e9f;
			float hi = -1e9f;
			for (int i = 2; i < m.outPos.length; i += 3) {
				lo = Math.min(lo, m.outPos[i]);
				hi = Math.max(hi, m.outPos[i]);
			}
			lying = new float[] {(lo + hi) / 2, head >= 0 && m.world[head * 12 + 11] < 0 ? -1 : 1};
		}
		return lying;
	}

	/** What the player is doing. */
	static final class State {
		float move; // blocks a second along the ground
		boolean back; // ...backwards
		float vy;
		boolean air;
		boolean crouch;
		boolean swim;
		boolean glide;
		boolean sit;
		boolean sleep;
		float attack; // 0..1 of a swing
		boolean hurt;
		float yaw; // where the head looks against the body, in degrees
		float pitch;
	}

	/** One player's model in motion. */
	static final class Motion {
		final Rig rig;
		private Clip clip;
		private float time;
		private float fade = 1;
		private float air;
		private Clip over; // a swing or a flinch on top
		private float overTime;
		private float swung;
		private boolean flinched;
		private final float[] pose;
		private final float[] from;
		private final float[] tmp;
		private final float[] world;
		private final float[] skin;
		final float[] outPos;
		final float[] outNor;

		Motion(Rig rig) {
			this.rig = rig;
			pose = new float[rig.bones * LOCAL];
			from = new float[rig.bones * LOCAL];
			tmp = new float[rig.bones * LOCAL];
			world = new float[rig.bones * 12];
			skin = new float[rig.bones * 12];
			outPos = new float[rig.vertices * 3];
			outNor = new float[rig.vertices * 3];
		}

		private static String want(State s, float air) {
			if (s.sleep) return "sleep";
			if (s.glide) return "glide";
			if (s.swim) return "swim";
			if (s.sit) return "sit";
			if (s.air && (s.vy > 0.1f || air > 0.12f)) return s.vy > 0 ? "jump" : "fall";
			boolean moving = s.move > 0.25f;
			if (s.crouch) return moving ? "sneakwalk" : "sneak";
			return moving ? "walk" : "idle";
		}

		/** Walk or run: whichever clip has to be sped up or slowed down least to keep the feet from sliding. */
		private String gait(float move) {
			Clip walk = rig.clip("walk");
			Clip run = rig.clip("run");
			if (walk.speed == 0 || run.speed == 0) return move > 5 ? "run" : "walk";
			double w = Math.abs(Math.log(move / walk.speed)) * (clip == walk ? 0.85 : 1);
			double r = Math.abs(Math.log(move / run.speed)) * (clip == run ? 0.85 : 1);
			return r < w ? "run" : "walk";
		}

		void step(State s, float dt) {
			air = s.air ? air + dt : 0;
			String want = want(s, air);
			if (want.equals("walk")) want = gait(s.move);
			// once off the ground the leap plays out before the fall takes over
			if (want.equals("fall") && clip != null && clip.name.equals("jump") && time < clip.dur) want = "jump";
			Clip next = rig.clip(want);
			if (next != clip) {
				System.arraycopy(pose, 0, from, 0, pose.length);
				// walking into running keeps the feet where they are in the step
				time = clip != null && clip.speed > 0 && next.speed > 0 ? time / clip.dur * next.dur : 0;
				fade = clip == null ? 1 : 0;
				clip = next;
			}
			time += dt * (clip.speed > 0 ? Math.max(0.5f, Math.min(2.2f, s.move / clip.speed)) * (s.back ? -1 : 1) : 1);
			if (clip.loop) time = (time % clip.dur + clip.dur) % clip.dur;
			else time = Math.min(time, clip.dur);
			fade = Math.min(1, fade + dt / FADE);
			sample(clip, time, pose);
			if (fade < 1) mix(from, 0, pose, 0, smooth(fade), pose, null);

			if (s.attack > 0 && (swung == 0 || s.attack < swung) && (over == null || !over.name.equals("attack") || overTime > over.dur * 0.55f)) {
				if (rig.clips.containsKey("attack")) {
					over = rig.clips.get("attack");
					overTime = 0;
				}
			} else if (s.hurt && !flinched && over == null && rig.clips.containsKey("hit")) {
				over = rig.clips.get("hit");
				overTime = 0;
			}
			swung = s.attack;
			flinched = s.hurt;
			if (over != null) {
				overTime += dt;
				if (overTime >= over.dur) {
					over = null;
				} else {
					sample(over, overTime, tmp);
					float k = Math.max(0, Math.min(1, Math.min(overTime / 0.07f, (over.dur - overTime) / 0.16f)));
					// standing still the whole body goes with it; otherwise the legs carry on
					mix(pose, 0, tmp, 0, smooth(k), pose, clip.name.equals("idle") ? null : rig.upper);
				}
			}
			place(s.yaw, s.pitch);
		}

		/** Local poses to one matrix per bone, with the head turned to where the player looks. */
		private void place(float yaw, float pitch) {
			float[] m = new float[12];
			for (int b = 0; b < rig.bones; b++) {
				int p = b * LOCAL;
				float x = pose[p + 3];
				float y = pose[p + 4];
				float z = pose[p + 5];
				float w = pose[p + 6];
				float sx = pose[p + 7];
				float sy = pose[p + 8];
				float sz = pose[p + 9];
				m[0] = (1 - 2 * (y * y + z * z)) * sx;
				m[1] = 2 * (x * y - z * w) * sy;
				m[2] = 2 * (x * z + y * w) * sz;
				m[3] = pose[p];
				m[4] = 2 * (x * y + z * w) * sx;
				m[5] = (1 - 2 * (x * x + z * z)) * sy;
				m[6] = 2 * (y * z - x * w) * sz;
				m[7] = pose[p + 1];
				m[8] = 2 * (x * z - y * w) * sx;
				m[9] = 2 * (y * z + x * w) * sy;
				m[10] = (1 - 2 * (x * x + y * y)) * sz;
				m[11] = pose[p + 2];
				if (rig.parent[b] < 0) System.arraycopy(m, 0, world, b * 12, 12);
				else mul(world, rig.parent[b] * 12, m, 0, world, b * 12);
				if (b == rig.head && (yaw != 0 || pitch != 0)) {
					turn(world, b * 12, Math.max(-70, Math.min(70, yaw)) * 0.85f, Math.max(-60, Math.min(60, pitch)) * 0.8f);
				}
				mul(world, b * 12, rig.inv, b * 12, skin, b * 12);
			}
		}

		/** Where a bone has moved the model, as a matrix (for effects that sit on it). */
		Matrix4f bone(int b) {
			int o = b * 12;
			return new Matrix4f(skin[o], skin[o + 4], skin[o + 8], 0, skin[o + 1], skin[o + 5], skin[o + 9], 0,
				skin[o + 2], skin[o + 6], skin[o + 10], 0, skin[o + 3], skin[o + 7], skin[o + 11], 1);
		}

		/** The skin over the bones: positions and normals of every vertex, in pixels. */
		void deform() {
			float[] m = new float[12];
			for (int i = 0; i < rig.vertices * 3; i += 3) {
				int a = rig.joint[i] * 12;
				float wa = rig.weight[i];
				if (wa > 0.996f) {
					System.arraycopy(skin, a, m, 0, 12);
				} else {
					int b = rig.joint[i + 1] * 12;
					int c = rig.joint[i + 2] * 12;
					float wb = rig.weight[i + 1];
					float wc = rig.weight[i + 2];
					for (int k = 0; k < 12; k++) m[k] = skin[a + k] * wa + skin[b + k] * wb + skin[c + k] * wc;
				}
				float x = rig.pos[i];
				float y = rig.pos[i + 1];
				float z = rig.pos[i + 2];
				outPos[i] = m[0] * x + m[1] * y + m[2] * z + m[3];
				outPos[i + 1] = m[4] * x + m[5] * y + m[6] * z + m[7];
				outPos[i + 2] = m[8] * x + m[9] * y + m[10] * z + m[11];
				float nx = rig.nor[i];
				float ny = rig.nor[i + 1];
				float nz = rig.nor[i + 2];
				outNor[i] = m[0] * nx + m[1] * ny + m[2] * nz;
				outNor[i + 1] = m[4] * nx + m[5] * ny + m[6] * nz;
				outNor[i + 2] = m[8] * nx + m[9] * ny + m[10] * nz;
			}
		}

		/** Adds the model, as it stands after deform(), to the mesh. */
		void emit(Matrix4f at, CosmeticModel.State st, CosmeticModel.Trans tr, int light, CosmeticMesh mesh) {
			Vector3f v = new Vector3f();
			float[] p = new float[rig.vertices * 3];
			float[] n = new float[rig.vertices * 3];
			for (int i = 0; i < p.length; i += 3) {
				at.transformPosition(v.set(outPos[i], outPos[i + 1], outPos[i + 2]));
				p[i] = v.x;
				p[i + 1] = v.y;
				p[i + 2] = v.z;
				at.transformDirection(v.set(outNor[i], outNor[i + 1], outNor[i + 2])).normalize();
				n[i] = v.x;
				n[i + 1] = v.y;
				n[i + 2] = v.z;
			}
			for (Group g : rig.groups) {
				if (!CosmeticModel.shows(g.form, g.face, g.power, st, tr)) continue;
				boolean see = (g.flags & CosmeticModel.SEE) != 0;
				int batch = see ? CosmeticMesh.SEE : CosmeticMesh.SOLID;
				int l = (g.flags & CosmeticModel.GLOW) != 0 ? CosmeticMesh.FULL_BRIGHT : light;
				int alpha = see ? g.alpha << 24 : 0xFF000000;
				for (int t = g.start * 3; t < (g.start + g.count) * 3; t += 3) {
					// the game draws four corners at a time: the last one twice
					for (int k = 0; k < 4; k++) {
						int i = rig.tri[t + Math.min(k, 2)];
						mesh.vertex(batch, p[i * 3], p[i * 3 + 1], p[i * 3 + 2], alpha | rig.rgb[i] & 0xFFFFFF, l, n[i * 3], n[i * 3 + 1], n[i * 3 + 2]);
					}
				}
			}
		}

		/** A clip's pose at a time, between its frames. */
		private void sample(Clip c, float t, float[] out) {
			int n = rig.bones * LOCAL;
			float f = Math.max(0, Math.min(1, t / c.dur)) * (c.frames - 1);
			int a = (int) f;
			int b = Math.min(c.frames - 1, a + 1);
			mix(c.data, a * n, c.data, b * n, f - a, out, null);
		}

		private void mix(float[] a, int ao, float[] b, int bo, float k, float[] out, boolean[] only) {
			for (int i = 0; i < rig.bones; i++) {
				int o = i * LOCAL;
				int p = ao + o;
				int q = bo + o;
				float t = only != null && !only[i] ? 0 : k;
				float dot = a[p + 3] * b[q + 3] + a[p + 4] * b[q + 4] + a[p + 5] * b[q + 5] + a[p + 6] * b[q + 6];
				float s = dot < 0 ? -t : t;
				float x = a[p + 3] * (1 - t) + b[q + 3] * s;
				float y = a[p + 4] * (1 - t) + b[q + 4] * s;
				float z = a[p + 5] * (1 - t) + b[q + 5] * s;
				float w = a[p + 6] * (1 - t) + b[q + 6] * s;
				float l = (float) Math.sqrt(x * x + y * y + z * z + w * w);
				if (l == 0) l = 1;
				for (int c = 0; c < 3; c++) out[o + c] = a[p + c] * (1 - t) + b[q + c] * t;
				out[o + 3] = x / l;
				out[o + 4] = y / l;
				out[o + 5] = z / l;
				out[o + 6] = w / l;
				for (int c = 7; c < 10; c++) out[o + c] = a[p + c] * (1 - t) + b[q + c] * t;
			}
		}
	}

	private static float smooth(float k) {
		return k * k * (3 - 2 * k);
	}

	/** out = a x b for 3x4 matrices kept in rows. */
	private static void mul(float[] a, int i, float[] b, int j, float[] out, int o) {
		for (int r = 0; r < 12; r += 4) {
			float x = a[i + r];
			float y = a[i + r + 1];
			float z = a[i + r + 2];
			float w = a[i + r + 3];
			out[o + r] = x * b[j] + y * b[j + 4] + z * b[j + 8];
			out[o + r + 1] = x * b[j + 1] + y * b[j + 5] + z * b[j + 9];
			out[o + r + 2] = x * b[j + 2] + y * b[j + 6] + z * b[j + 10];
			out[o + r + 3] = x * b[j + 3] + y * b[j + 7] + z * b[j + 11] + w;
		}
	}

	/** Turns a bone where it stands: yaw about the model's up, then pitch about its side. */
	private static void turn(float[] m, int o, float yaw, float pitch) {
		float cy = (float) Math.cos(Math.toRadians(yaw));
		float sy = (float) Math.sin(Math.toRadians(yaw));
		float cp = (float) Math.cos(Math.toRadians(pitch));
		float sp = (float) Math.sin(Math.toRadians(pitch));
		for (int c = 0; c < 3; c++) {
			float x = m[o + c];
			float y = m[o + 4 + c];
			float z = m[o + 8 + c];
			float y1 = cp * y - sp * z;
			float z1 = sp * y + cp * z;
			m[o + c] = cy * x + sy * z1;
			m[o + 4 + c] = y1;
			m[o + 8 + c] = -sy * x + cy * z1;
		}
	}
}
