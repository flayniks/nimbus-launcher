package dev.flayniks.nimbus.forge;

import java.util.List;
import java.util.Map;
//#if MC >= 10800
import net.minecraftforge.fml.relauncher.IFMLLoadingPlugin;
//#else
import cpw.mods.fml.relauncher.IFMLLoadingPlugin;
//#endif

/** Where Forge meets Nimbus Core: before the game's classes load, so the Weaver can put its hooks in. */
@IFMLLoadingPlugin.Name("Nimbus Core")
@IFMLLoadingPlugin.TransformerExclusions("dev.flayniks.nimbus")
@IFMLLoadingPlugin.SortingIndex(1500) // past 1000 the game's classes come with Forge's names
public final class NimbusPlugin implements IFMLLoadingPlugin {
	//#if MC < 10800
	static {
		sortable();
	}

	/**
	 * Forge for 1.7.2 (and the first for 1.7.10) sorts a list while its launcher goes through it. Java 8 takes that
	 * badly and the game never starts, so Forge gets to sort the same list by way of another that nobody minds.
	 */
	@SuppressWarnings("unchecked")
	private static void sortable() {
		try {
			Map<String, Object> blackboard = net.minecraft.launchwrapper.Launch.blackboard;
			Object list = blackboard.get("Tweaks");
			if (list instanceof java.util.ArrayList) blackboard.put("Tweaks", new Tweaks((List<Object>) list));
		} catch (NoSuchFieldError e) {
			// 1.6.1 and 1.6.2 have neither the list nor the trouble
		} catch (Throwable t) {
			System.err.println("[Nimbus] " + t);
		}
	}

	private static final class Tweaks extends java.util.AbstractList<Object> {
		private final List<Object> list;

		Tweaks(List<Object> list) {
			this.list = list;
		}

		@Override
		public Object get(int i) {
			return list.get(i);
		}

		@Override
		public Object set(int i, Object v) {
			return list.set(i, v);
		}

		@Override
		public void add(int i, Object v) {
			list.add(i, v);
		}

		@Override
		public Object remove(int i) {
			return list.remove(i);
		}

		@Override
		public int size() {
			return list.size();
		}
	}
	//#endif

	@Override
	public String[] getASMTransformerClass() {
		return new String[] {"dev.flayniks.nimbus.forge.Weaver"};
	}

	@Override
	public String getModContainerClass() {
		return null;
	}

	@Override
	public String getSetupClass() {
		return null;
	}

	@Override
	public void injectData(Map<String, Object> data) {
		//#if MC < 10700
		last();
		//#endif
	}

	//#if MC < 10700
	/**
	 * Forge up to 1.6.3 doesn't know the order mods ask for: they all get to see the game's code before its names are
	 * Forge's, and the Weaver goes by those. So whatever comes after it goes in front of it.
	 */
	@SuppressWarnings("unchecked")
	private static void last() {
		try {
			ClassLoader loader = NimbusPlugin.class.getClassLoader();
			if (loader.getResource("cpw/mods/fml/relauncher/IFMLLoadingPlugin$SortingIndex.class") != null) return;
			java.lang.reflect.Field f = loader.getClass().getDeclaredField("transformers");
			f.setAccessible(true);
			f.set(loader, new Transformers((List<Object>) f.get(loader)));
		} catch (Throwable t) {
			System.err.println("[Nimbus] " + t);
		}
	}

	private static final class Transformers extends java.util.ArrayList<Object> {
		Transformers(List<Object> list) {
			for (Object t : list) add(t);
		}

		@Override
		public boolean add(Object t) {
			int at = size();
			while (at > 0 && get(at - 1) instanceof Weaver) at--;
			add(at, t);
			return true;
		}
	}
	//#endif

	@Override
	public String getAccessTransformerClass() {
		return null;
	}
}
