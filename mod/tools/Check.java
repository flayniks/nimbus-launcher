import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;

/**
 * Does a built Nimbus Core jar fit a Minecraft version? Lists every class, method and field of the game
 * it uses, every mixin hook and every override that is not there in that version.
 *
 * java -cp asm.jar:asm-tree.jar mod/tools/Check.java <mod.jar> <minecraft.jar in the mod's names> [the version it was built against]
 *
 * With the third jar it also tells which overrides stopped being overrides.
 */
public class Check {
	static Map<String, ClassNode> read(String jar) throws IOException {
		Map<String, ClassNode> out = new HashMap<>();
		try (ZipFile z = new ZipFile(jar)) {
			for (ZipEntry e : Collections.list(z.entries())) {
				if (!e.getName().endsWith(".class") || e.getName().startsWith("META-INF")) continue;
				ClassNode n = new ClassNode();
				try (InputStream in = z.getInputStream(e)) {
					new ClassReader(in).accept(n, ClassReader.SKIP_FRAMES | ClassReader.SKIP_DEBUG);
				}
				out.put(n.name, n);
			}
		}
		return out;
	}

	static Map<String, ClassNode> mod, mc;

	static boolean game(String c) {
		return c.startsWith("net/minecraft/") || c.startsWith("com/mojang/blaze3d/") || c.startsWith("com/mojang/renderpearl/") || c.startsWith("com/mojang/math/");
	}

	static ClassNode node(String c, Map<String, ClassNode> mc) {
		ClassNode n = mod.get(c);
		return n != null ? n : mc.get(c);
	}

	/** 1 found, 0 not there, -1 can't tell (it leaves the game: Java's own classes, libraries) */
	static int has(String c, String name, String desc, boolean field, Map<String, ClassNode> mc) {
		ClassNode n = node(c, mc);
		if (n == null) return game(c) ? 0 : c.equals("java/lang/Object") ? object(name) : -1;
		if (field) {
			for (FieldNode f : n.fields) if (f.name.equals(name) && f.desc.equals(desc)) return found(n, f.access);
		} else {
			for (MethodNode m : n.methods) if (m.name.equals(name) && m.desc.equals(desc)) return found(n, m.access);
			if (name.equals("<init>")) return 0; // those aren't inherited
		}
		int best = 0;
		List<String> up = new ArrayList<>(n.interfaces);
		if (n.superName != null) up.add(n.superName);
		for (String s : up) {
			int h = has(s, name, desc, field, mc);
			if (h == 1) return 1;
			if (h == -1) best = -1;
		}
		return best;
	}

	static ClassNode owner;
	static int access;

	static int found(ClassNode n, int how) {
		owner = n;
		access = how;
		return 1;
	}

	/** May this class use what has() just found? */
	static boolean open(ClassNode from) {
		if ((access & Opcodes.ACC_PUBLIC) != 0 || !mc.containsKey(owner.name)) return true;
		if ((access & Opcodes.ACC_PROTECTED) == 0) return false;
		for (ClassNode c = from; c != null; c = c.superName == null ? null : node(c.superName, mc)) if (c == owner) return true;
		return false;
	}

	static void use(ClassNode from, String owner, String name, String desc, boolean field, String where) {
		int h = has(owner, name, desc, field, mc);
		String what = (field ? "field " : "method ") + owner + "." + name + (field ? " " : "") + desc;
		if (h == 0) report(what, where);
		else if (h == 1 && !open(from)) report(what + " is closed", where);
	}

	static int object(String name) {
		access = Opcodes.ACC_PUBLIC;
		return Set.of("<init>", "getClass", "hashCode", "equals", "toString", "notify", "notifyAll", "wait", "clone", "finalize").contains(name) ? 1 : 0;
	}

	static final Map<String, TreeSet<String>> bad = new TreeMap<>();

	static void report(String what, String where) {
		bad.computeIfAbsent(what, k -> new TreeSet<>()).add(where.replace("dev/flayniks/nimbus/", ""));
	}

	static void type(Type t, String where) {
		if (t.getSort() == Type.ARRAY) type(t.getElementType(), where);
		else if (t.getSort() == Type.OBJECT && game(t.getInternalName()) && !mc.containsKey(t.getInternalName())) report("class " + t.getInternalName(), where);
	}

	static void handle(ClassNode from, Handle h, String where) {
		use(from, h.getOwner(), h.getName(), h.getDesc(), h.getTag() <= Opcodes.H_PUTSTATIC, where);
	}

	public static void main(String[] a) throws Exception {
		mod = read(a[0]);
		mc = read(a[1]);
		Map<String, ClassNode> built = a.length > 2 ? read(a[2]) : null;
		for (ClassNode c : mod.values()) {
			List<String> targets = new ArrayList<>();
			for (AnnotationNode an : all(c.visibleAnnotations, c.invisibleAnnotations)) {
				if (!an.desc.endsWith("/mixin/Mixin;")) continue;
				for (Object t : list(an, "value")) targets.add(((Type) t).getInternalName());
				for (Object t : list(an, "targets")) targets.add(((String) t).replace('.', '/'));
			}
			boolean mixin = !targets.isEmpty();
			List<String> there = targets.stream().filter(mc::containsKey).toList();
			if (mixin && there.isEmpty()) report("mixin target " + targets, c.name);
			for (MethodNode m : c.methods) {
				String where = c.name + "." + m.name;
				if (mixin) hook(c, m, there);
				else if (built != null && !m.name.startsWith("<") && (m.access & (Opcodes.ACC_STATIC | Opcodes.ACC_PRIVATE)) == 0 && overrides(c, m, built) && !overrides(c, m, mc)) report("override " + m.name + m.desc, c.name);
				for (Type t : Type.getArgumentTypes(m.desc)) type(t, where);
				type(Type.getReturnType(m.desc), where);
				for (AbstractInsnNode i : m.instructions) {
					if (i instanceof MethodInsnNode n) {
						if (n.owner.startsWith("[")) continue;
						if (mixin && n.owner.equals(c.name)) continue;
						use(c, n.owner, n.name, n.desc, false, where);
					} else if (i instanceof FieldInsnNode n) {
						if (mixin && n.owner.equals(c.name)) continue;
						use(c, n.owner, n.name, n.desc, true, where);
					} else if (i instanceof TypeInsnNode n) {
						type(Type.getObjectType(n.desc), where);
					} else if (i instanceof LdcInsnNode n && n.cst instanceof Type t && t.getSort() != Type.METHOD) {
						type(t, where);
					} else if (i instanceof InvokeDynamicInsnNode n) {
						for (Object o : n.bsmArgs) if (o instanceof Handle h) handle(c, h, where);
					}
				}
			}
			if (mixin) {
				for (FieldNode f : c.fields) {
					if (all(f.visibleAnnotations, f.invisibleAnnotations).stream().noneMatch(x -> x.desc.endsWith("/Shadow;"))) continue;
					for (String t : there) if (has(t, f.name, f.desc, true, mc) == 0) report("shadow field " + t + "." + f.name + " " + f.desc, c.name);
				}
			} else if ((c.access & (Opcodes.ACC_ABSTRACT | Opcodes.ACC_INTERFACE)) == 0) {
				missing(c);
			}
		}
		bad.forEach((k, v) -> System.out.println(k + "\n      in " + String.join(", ", v)));
		System.out.println(bad.isEmpty() ? "fits" : bad.size() + " things don't fit");
	}

	/** Is every abstract method of the game's classes above filled in? */
	static void missing(ClassNode c) {
		Set<String> have = new HashSet<>();
		Map<String, String> need = new LinkedHashMap<>();
		Deque<String> todo = new ArrayDeque<>(List.of(c.name));
		Set<String> seen = new HashSet<>();
		while (!todo.isEmpty()) {
			String s = todo.poll();
			ClassNode n = node(s, mc);
			if (n == null || !seen.add(s)) continue;
			for (MethodNode m : n.methods) {
				if ((m.access & Opcodes.ACC_ABSTRACT) != 0) need.putIfAbsent(m.name + m.desc, s);
				else have.add(m.name + m.desc);
			}
			if (n.superName != null) todo.add(n.superName);
			todo.addAll(n.interfaces);
		}
		need.forEach((k, v) -> {
			if (!have.contains(k) && game(v)) report("must fill in " + v + "." + k, c.name);
		});
	}

	static boolean overrides(ClassNode c, MethodNode m, Map<String, ClassNode> mc) {
		List<String> up = new ArrayList<>(c.interfaces);
		up.add(c.superName);
		for (String s : up) {
			ClassNode n = node(s, mc);
			if (n == null) continue;
			if (mc.containsKey(s)) for (MethodNode x : n.methods) if (x.name.equals(m.name) && x.desc.equals(m.desc)) return true;
			if (overrides(n, m, mc)) return true;
		}
		return false;
	}

	static void hook(ClassNode c, MethodNode m, List<String> targets) {
		for (AnnotationNode an : all(m.visibleAnnotations, m.invisibleAnnotations)) {
			if (an.desc.endsWith("/Shadow;")) {
				for (String t : targets) if (has(t, m.name, m.desc, false, mc) == 0) report("shadow " + t + "." + m.name + m.desc, c.name);
				continue;
			}
			List<?> methods = list(an, "method");
			if (methods.isEmpty()) continue;
			boolean inject = an.desc.endsWith("/injection/Inject;");
			String found = null;
			for (Object o : methods) for (String t : targets) for (MethodNode x : mc.get(t).methods) {
				String want = ((String) o).replaceAll("^L[^;]+;(?=[^)]*\\()", "");
				if (!(want.contains("(") ? (x.name + x.desc).equals(want) : x.name.equals(want.replace("*", "")))) continue;
				found = found == null ? x.desc : found;
				if (inject && !fits(m, x)) report("hook " + t + "." + want + " is now " + x.name + x.desc, c.name + "." + m.name);
			}
			if (found == null) report("hook " + methods + " in " + targets, c.name + "." + m.name);
		}
	}

	/** An @Inject takes all of the method's arguments or none, then what @Local asks for. */
	static boolean fits(MethodNode m, MethodNode x) {
		Type[] mine = Type.getArgumentTypes(m.desc);
		Type[] its = Type.getArgumentTypes(x.desc);
		int ci = 0;
		while (ci < mine.length && !mine[ci].getClassName().contains(".injection.callback.CallbackInfo")) ci++;
		return ci == 0 || Arrays.equals(Arrays.copyOf(mine, ci), its);
	}

	static List<?> list(AnnotationNode an, String key) {
		if (an.values == null) return List.of();
		for (int i = 0; i < an.values.size(); i += 2) {
			if (an.values.get(i).equals(key)) return an.values.get(i + 1) instanceof List<?> l ? l : List.of(an.values.get(i + 1));
		}
		return List.of();
	}

	static List<AnnotationNode> all(List<AnnotationNode> x, List<AnnotationNode> y) {
		List<AnnotationNode> out = new ArrayList<>();
		if (x != null) out.addAll(x);
		if (y != null) out.addAll(y);
		return out;
	}
}
