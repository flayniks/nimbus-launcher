package dev.flayniks.nimbus.forge;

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
	}

	@Override
	public String getAccessTransformerClass() {
		return null;
	}
}
