//#if MC >= 11600
package dev.flayniks.nimbus.mixin;

import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Putting a widget on a screen that listens but isn't drawn (see Hooks.addQuietly for before 1.16). */
@Mixin(Screen.class)
public interface ScreenAccess {
	@Invoker("addWidget")
	GuiEventListener nimbus$addWidget(GuiEventListener widget);
}
//#endif
