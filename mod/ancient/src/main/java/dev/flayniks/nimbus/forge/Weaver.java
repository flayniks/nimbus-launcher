package dev.flayniks.nimbus.forge;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import dev.flayniks.nimbus.EarlyScreen;
import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FrameNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Forge has no Mixin before 1.14, and the mods that bring one don't agree on which. Nimbus needs a dozen calls to its
 * Hooks in the game's code, no more, so it puts them there itself: at the start or end of a method, or next to a
 * call inside one. A place that isn't there (another version, another mod's changes) is left out.
 */
public final class Weaver implements IClassTransformer {
	private static final String HOOKS = "dev/flayniks/nimbus/Hooks";

	private enum At {
		/** At the start; a hook that answers true ends the method there. */
		START,
		/** Before every way out. By then the method may have forgotten its own arguments, so these hooks get none. */
		END,
		/** The same with what the method gives back, which the hook may swap. */
		RESULT,
		/** Right before a call to `target` inside. */
		BEFORE,
		/** Right after it. */
		AFTER,
		/** Instead of it: the hook gets what the call would have. */
		INSTEAD
	}

	private static final class Hook {
		/** The methods it goes into, by Forge's names; none for all of them. */
		final String[] methods;
		final At at;
		final String target;
		final String hook;
		final String desc;

		Hook(At at, String target, String hook, String desc, String... methods) {
			this.at = at;
			this.target = target;
			this.hook = hook;
			this.desc = desc;
			this.methods = methods;
		}

		boolean wants(String method) {
			for (String m : methods) if (m.equals(method)) return true;
			return methods.length == 0;
		}
	}

	private static final Map<String, List<Hook>> HOOKED = new HashMap<>();
	private static final String O = "Ljava/lang/Object;";

	private static void hook(String owner, At at, String target, String hook, String desc, String... methods) {
		HOOKED.computeIfAbsent(owner, k -> new ArrayList<>()).add(new Hook(at, target, hook, desc, methods));
	}

	static {
		hook("net.minecraft.client.Minecraft", At.END, null, "tick", "()V", "func_71407_l");
		// each key press as the game takes it from the list: a quick tap can be over before the next frame looks
		hook("net.minecraft.client.Minecraft", At.AFTER, "next", "key", "()V");
		hook("net.minecraft.client.gui.GuiScreen", At.AFTER, "next", "key", "()V");
		hook("net.minecraft.client.renderer.EntityRenderer", At.AFTER, "func_175180_a", "hud", "()V");
		hook("net.minecraft.client.renderer.EntityRenderer", At.AFTER, "func_73830_a", "hud", "()V");
		hook("net.minecraft.client.Minecraft", At.START, null, "mojang", "()Z", "func_71357_I", "func_180510_a");
		hook("net.minecraft.client.Minecraft", At.END, null, "started", "()V", "func_71384_a");
		//#if MC >= 10800
		// not where it's called from: OptiFine calls it its own way
		hook("net.minecraftforge.client.ForgeHooksClient", At.START, null, "beforeScreen", "()V", "drawScreen");
		hook("net.minecraftforge.client.ForgeHooksClient", At.END, null, "afterScreen", "()V", "drawScreen");
		//#else
		hook("net.minecraft.client.renderer.EntityRenderer", At.BEFORE, "func_73863_a", "beforeScreen", "()V");
		hook("net.minecraft.client.renderer.EntityRenderer", At.AFTER, "func_73863_a", "afterScreen", "()V");
		//#endif
		hook("net.minecraft.client.gui.GuiMainMenu", At.START, null, "menuBackground", "()Z", "func_73971_c");
		hook("net.minecraft.client.gui.GuiMainMenu", At.INSTEAD, "func_73733_a", "menuFade", "(" + O + "IIIIII)V", "func_73863_a");
		hook("net.minecraft.client.gui.GuiScreen", At.START, null, "mouse", "(" + O + ")Z", "func_146274_d", "func_73867_d");
		hook("net.minecraft.client.gui.inventory.GuiInventory", At.START, null, "dollIn", "()V", "func_147046_a", "func_110423_a");
		hook("net.minecraft.client.gui.inventory.GuiInventory", At.END, null, "dollOut", "()V", "func_147046_a", "func_110423_a");

		String hands = "net.minecraft.client.multiplayer.PlayerControllerMP";
		hook(hands, At.START, null, "attacked", "(" + O + O + O + ")V", "func_78764_a");
		//#if MC >= 10800
		hook(hands, At.START, null, "breaking", "(" + O + O + ")V", "func_187103_a", "func_178888_a");
		//#else
		hook(hands, At.START, null, "breaking", "(" + O + "III)V", "func_78751_a");
		//#endif
		hook(hands, At.RESULT, null, "broke", "(Z)Z", "func_187103_a", "func_178888_a", "func_78751_a");
		hook(hands, At.START, null, "placing", "()V", "func_187099_a", "func_178890_a", "func_78760_a");
		hook(hands, At.END, null, "placed", "()V", "func_187099_a", "func_178890_a", "func_78760_a");

		hook("net.minecraft.entity.player.EntityPlayer", At.START, null, "naming", "(" + O + ")V", "func_145748_c_", "func_96090_ax");
		hook("net.minecraft.entity.player.EntityPlayer", At.RESULT, null, "displayName", "(" + O + ")" + O, "func_145748_c_", "func_96090_ax");
		//#if MC >= 10800
		hook("net.minecraft.client.gui.GuiPlayerTabOverlay", At.START, null, "listing", "(" + O + O + ")V", "func_175243_a");
		hook("net.minecraft.client.gui.GuiPlayerTabOverlay", At.RESULT, null, "tabName", "(" + O + ")" + O, "func_175243_a");
		hook("net.minecraft.client.settings.GameSettings", At.START, null, "sendSettings", "()Z", "func_82879_c");
		//#else
		hook("net.minecraftforge.client.GuiIngameForge", At.INSTEAD, "func_96667_a", "tabName", "(" + O + "Ljava/lang/String;)Ljava/lang/String;");
		//#endif

		hook("net.minecraft.client.renderer.RenderGlobal", At.START, null, "drawing", "(" + O + O + O + "F)V", "func_180446_a", "func_147589_a", "func_72713_a");
		hook("net.minecraft.client.renderer.RenderGlobal", At.END, null, "entities", "()V", "func_180446_a", "func_147589_a", "func_72713_a");
		hook("net.minecraft.client.renderer.entity.RenderPlayer", At.START, null, "shrink", "(" + O + O + ")V", "func_77041_b");
		//#if MC >= 10700
		hook("SplashProgress", At.BEFORE, "acquireUninterruptibly", "loading", "()V", "run");
		hook("SplashProgress", At.BEFORE, "releaseContext", "loaded", "()V", "clearGL");
		//#endif
	}

	@Override
	public byte[] transform(String name, String transformedName, byte[] bytes) {
		EarlyScreen.step();
		if (bytes == null || transformedName == null) return bytes;
		// Forge's loading screen is drawn by a class without a name inside SplashProgress
		String key = transformedName.contains(".fml.client.SplashProgress$") ? "SplashProgress" : transformedName;
		List<Hook> hooks = HOOKED.get(key);
		if (hooks == null) return bytes;
		try {
			ClassNode c = new ClassNode();
			new ClassReader(bytes).accept(c, 0);
			boolean changed = false;
			for (Hook h : hooks) {
				boolean in = false;
				for (MethodNode m : c.methods) {
					if ((m.access & (Opcodes.ACC_BRIDGE | Opcodes.ACC_ABSTRACT | Opcodes.ACC_NATIVE)) == 0 && h.wants(m.name)) in |= weave(m, h);
				}
				changed |= in;
				if (in && System.getProperty("nimbus.debug") != null) System.out.println("[Nimbus] " + h.hook + " is in " + transformedName);
			}
			if (!changed) return bytes;
			ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
			c.accept(w);
			return w.toByteArray();
		} catch (Throwable t) {
			System.err.println("[Nimbus] Left " + transformedName + " as it was: " + t);
			return bytes;
		}
	}

	private static boolean weave(MethodNode m, Hook h) {
		boolean done = false;
		if (h.at == At.START) {
			InsnList in = new InsnList();
			arguments(in, m, Type.getArgumentTypes(h.desc));
			in.add(call(h));
			if (h.desc.endsWith(")Z")) {
				LabelNode on = new LabelNode();
				in.add(new JumpInsnNode(Opcodes.IFEQ, on));
				in.add(new InsnNode(Opcodes.RETURN));
				in.add(on);
				in.add(new FrameNode(Opcodes.F_SAME, 0, null, 0, null));
			}
			m.instructions.insert(in);
			return true;
		}
		for (AbstractInsnNode i : m.instructions.toArray()) {
			int op = i.getOpcode();
			if (h.at == At.END || h.at == At.RESULT) {
				if (op < Opcodes.IRETURN || op > Opcodes.RETURN) continue;
				InsnList in = new InsnList();
				in.add(call(h));
				Type back = Type.getReturnType(m.desc);
				if (h.at == At.RESULT && back.getSort() == Type.OBJECT) in.add(new TypeInsnNode(Opcodes.CHECKCAST, back.getInternalName()));
				m.instructions.insertBefore(i, in);
				done = true;
			} else if (i instanceof MethodInsnNode && ((MethodInsnNode) i).name.equals(h.target)) {
				if (h.at == At.BEFORE) m.instructions.insertBefore(i, call(h));
				else if (h.at == At.AFTER) m.instructions.insert(i, call(h));
				else m.instructions.set(i, call(h));
				done = true;
			}
		}
		return done;
	}

	/** Loads the method's own `this` and arguments, as many as the hook takes. */
	private static void arguments(InsnList in, MethodNode m, Type[] wanted) {
		int slot = 0;
		List<Integer> slots = new ArrayList<>();
		if ((m.access & Opcodes.ACC_STATIC) == 0) slots.add(slot++);
		for (Type t : Type.getArgumentTypes(m.desc)) {
			slots.add(slot);
			slot += t.getSize();
		}
		for (int i = 0; i < wanted.length; i++) in.add(new VarInsnNode(wanted[i].getOpcode(Opcodes.ILOAD), slots.get(i)));
	}

	private static MethodInsnNode call(Hook h) {
		return new MethodInsnNode(Opcodes.INVOKESTATIC, HOOKS, h.hook, h.desc); // ASM 4 knows no fifth
	}
}
