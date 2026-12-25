package dev.flayniks.nimbus.mixin;

import net.minecraft.client.gui.components.AbstractWidget;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** A widget's height: buttons half out of a scrolling list are only clickable where they show (1.20 and 1.20.1 have no setter). */
@Mixin(AbstractWidget.class)
public interface WidgetAccess {
	@Accessor("height")
	void nimbus$setHeight(int height);
}
