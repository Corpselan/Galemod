package gale.engine.mixin.accessor;

import net.minecraft.item.ItemTool;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** A tool's attack damage (private in vanilla; Augustus added a getter, AutoTool compares weapons with it). */
@Mixin(ItemTool.class)
public interface ItemToolAccessor {
   @Accessor("damageVsEntity")
   float gale$getDamageVsEntity();
}
