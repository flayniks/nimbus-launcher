// Forge 1.13.2 has no Mixin yet: this has the game call dev.flayniks.nimbus.Hooks where the mixins sit in newer
// versions. Everything is by Forge's own numbers, as the game runs. Nothing here branches, so there are no frames to mind.

var Opcodes = Java.type('org.objectweb.asm.Opcodes');
var Type = Java.type('org.objectweb.asm.Type');
var InsnList = Java.type('org.objectweb.asm.tree.InsnList');
var VarInsnNode = Java.type('org.objectweb.asm.tree.VarInsnNode');
var TypeInsnNode = Java.type('org.objectweb.asm.tree.TypeInsnNode');
var MethodInsnNode = Java.type('org.objectweb.asm.tree.MethodInsnNode');

var O = 'Ljava/lang/Object;';

// class -> [where, what it's about there, hook, its descriptor, the methods]
// START and END take the method's own `this` and arguments, as many as the hook wants; RESULT what's returned first
var HOOKS = {
	'net.minecraft.client.Minecraft': [
		['BEFORE', 'begin', 'loading', '()V', 'func_71384_a'],
		['INSTEAD', 'func_195547_ap', 'picture', '(' + O + ')V', 'func_71384_a'],
		['END', null, 'loaded', '()V', 'func_71384_a'],
		['END', null, 'tick', '()V', 'func_71407_l']
	],
	'net.minecraft.client.KeyboardListener': [['START', null, 'key', '()V', 'func_197961_a']],
	'net.minecraft.util.ResourceLocation': [['END', null, 'named', '()V', '<init>']],
	'net.minecraft.client.renderer.GameRenderer': [['AFTER', 'func_175180_a', 'hud', '()V', 'func_195458_a']],
	'net.minecraftforge.client.ForgeHooksClient': [
		['START', null, 'beforeScreen', '()V', 'drawScreen'],
		['END', null, 'afterScreen', '()V', 'drawScreen']
	],
	'net.minecraft.client.gui.GuiMainMenu': [
		['END', null, 'titleInit', '(' + O + ')V', 'func_73866_w_'],
		['INSTEAD', 'func_209144_a', 'panorama', '(' + O + 'F)V', 'func_73863_a']
	],
	'net.minecraft.client.gui.GuiIngameMenu': [['END', null, 'pauseInit', '(' + O + ')V', 'func_73866_w_']],
	'net.minecraft.client.gui.inventory.GuiInventory': [
		['START', null, 'dollIn', '()V', 'func_147046_a'],
		['END', null, 'dollOut', '()V', 'func_147046_a']
	],
	'net.minecraft.client.multiplayer.PlayerControllerMP': [
		['START', null, 'attacked', '(' + O + O + O + ')V', 'func_78764_a'],
		['START', null, 'breaking', '(' + O + O + ')V', 'func_187103_a'],
		['RESULT', null, 'broke', '(Z)Z', 'func_187103_a'],
		['START', null, 'placing', '(' + O + O + O + O + O + ')V', 'func_187099_a'],
		['END', null, 'placed', '()V', 'func_187099_a']
	],
	'net.minecraft.entity.player.EntityPlayer': [['RESULT', null, 'displayName', '(' + O + O + ')' + O, 'func_145748_c_']],
	'net.minecraft.client.gui.GuiPlayerTabOverlay': [['RESULT', null, 'tabName', '(' + O + O + O + ')' + O, 'func_200262_a']],
	'net.minecraft.client.GameSettings': [['FIELD', 'field_178882_aU', 'layers', '(' + O + ')' + O, 'func_82879_c']],
	'net.minecraft.client.renderer.WorldRenderer': [['END', null, 'entities', '(' + O + O + O + 'F)V', 'func_180446_a']],
	'net.minecraft.client.renderer.entity.RenderPlayer': [['END', null, 'shrink', '(' + O + O + ')V', 'func_77041_b']]
};

function call(hook) {
	return new MethodInsnNode(Opcodes.INVOKESTATIC, 'dev/flayniks/nimbus/Hooks', hook[2], hook[3], false);
}

/** The call, behind the method's own `this` and arguments: all the hook takes but the first `have`. */
function withArguments(m, hook, have) {
	var list = new InsnList();
	var slots = [];
	var slot = 0;
	if ((m.access & Opcodes.ACC_STATIC) === 0) slots.push(slot++);
	var own = Type.getArgumentTypes(m.desc);
	for (var i = 0; i < own.length; i++) {
		slots.push(slot);
		slot += own[i].getSize();
	}
	var wanted = Type.getArgumentTypes(hook[3]);
	for (var j = have; j < wanted.length; j++) list.add(new VarInsnNode(wanted[j].getOpcode(Opcodes.ILOAD), slots[j - have]));
	list.add(call(hook));
	return list;
}

function weave(m, hook) {
	var at = hook[0];
	if (at === 'START') {
		m.instructions.insert(withArguments(m, hook, 0));
		return true;
	}
	var done = false;
	var all = m.instructions.toArray();
	for (var i = 0; i < all.length; i++) {
		var insn = all[i];
		var op = insn.getOpcode();
		if (at === 'END' || at === 'RESULT') {
			if (op < Opcodes.IRETURN || op > Opcodes.RETURN) continue;
			var list = withArguments(m, hook, at === 'RESULT' ? 1 : 0);
			var back = Type.getReturnType(m.desc);
			if (at === 'RESULT' && op === Opcodes.ARETURN) list.add(new TypeInsnNode(Opcodes.CHECKCAST, back.getInternalName()));
			m.instructions.insertBefore(insn, list);
			done = true;
		} else if (at === 'FIELD') {
			if (op !== Opcodes.GETFIELD || insn.name !== hook[1]) continue;
			m.instructions.insert(insn, new TypeInsnNode(Opcodes.CHECKCAST, Type.getType(insn.desc).getInternalName()));
			m.instructions.insert(insn, call(hook));
			done = true;
		} else if (insn instanceof MethodInsnNode && insn.name === hook[1]) {
			if (at === 'BEFORE') m.instructions.insertBefore(insn, call(hook));
			else if (at === 'AFTER') m.instructions.insert(insn, call(hook));
			else m.instructions.set(insn, call(hook));
			done = true;
		}
	}
	return done;
}

function transformer(name, hooks) {
	return function (node) {
		for (var h = 0; h < hooks.length; h++) {
			var done = false;
			for (var i = 0; i < node.methods.size(); i++) {
				var m = node.methods.get(i);
				if (m.name !== hooks[h][4] || (m.access & (Opcodes.ACC_BRIDGE | Opcodes.ACC_ABSTRACT)) !== 0) continue;
				if (weave(m, hooks[h])) done = true;
			}
			if (!done) print('[Nimbus] No place for ' + hooks[h][2] + ' in ' + name);
		}
		return node;
	};
}

function initializeCoreMod() {
	var out = {};
	for (var name in HOOKS) out[name] = {'target': {'type': 'CLASS', 'name': name}, 'transformer': transformer(name, HOOKS[name])};
	return out;
}
