package gale.engine.mixin;

import gale.engine.hook.EngineHooks;
import net.minecraft.client.multiplayer.PlayerControllerMP;
import net.minecraft.entity.Entity;
import net.minecraft.entity.player.EntityPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Augustus's AttackEntity event and its "last damaging hit" time. */
@Mixin(PlayerControllerMP.class)
public abstract class MixinPlayerControllerMP {
   @Inject(method = "attackEntity", at = @At("HEAD"))
   private void gale$attack(EntityPlayer player, Entity target, CallbackInfo ci) {
      EngineHooks.onAttackEntity(target);
   }
}
