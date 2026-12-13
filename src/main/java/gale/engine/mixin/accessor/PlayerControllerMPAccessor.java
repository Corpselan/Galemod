package gale.engine.mixin.accessor;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;
import net.minecraft.client.multiplayer.PlayerControllerMP;

/** Private PlayerControllerMP members Augustus's code uses (made public in Augustus's patched vanilla). */
@Mixin(PlayerControllerMP.class)
public interface PlayerControllerMPAccessor {
   @Accessor("currentPlayerItem")
   int gale$getCurrentPlayerItem();

   @Accessor("currentPlayerItem")
   void gale$setCurrentPlayerItem(int value);

   @Accessor("isHittingBlock")
   boolean gale$getIsHittingBlock();

   @Accessor("isHittingBlock")
   void gale$setIsHittingBlock(boolean value);

   @Accessor("blockHitDelay")
   int gale$getBlockHitDelay();

   @Accessor("blockHitDelay")
   void gale$setBlockHitDelay(int value);

   @Invoker("syncCurrentPlayItem")
   void gale$invokeSyncCurrentPlayItem();
}
