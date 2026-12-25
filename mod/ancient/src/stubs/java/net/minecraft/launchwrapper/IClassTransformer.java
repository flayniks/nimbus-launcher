package net.minecraft.launchwrapper;

/** Only here to compile against; the game's launcher brings the real one. Not in the jar. */
public interface IClassTransformer {
	byte[] transform(String name, String transformedName, byte[] basicClass);
}
