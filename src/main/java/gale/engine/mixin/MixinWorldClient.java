package gale.engine.mixin;

import gale.engine.hook.EngineHooks;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityLivingBase;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Augustus's tracked entities (ids for server-position packets) and their spawn positions. */
@Mixin(WorldClient.class)
public abstract class MixinWorldClient {
   @Inject(method = "<init>", at = @At("RETURN"))
   private void gale$created(CallbackInfo ci) {
      EngineHooks.onWorldCreated();
   }

   @Inject(method = "addEntityToWorld", at = @At("TAIL"))
   private void gale$added(int id, Entity entity, CallbackInfo ci) {
      EngineHooks.onEntityAdded(id, entity);
      if (entity instanceof EntityLivingBase) {
         EngineHooks.onSpawned((EntityLivingBase)entity, entity.serverPosX, entity.serverPosY, entity.serverPosZ);
      }
   }

   @Inject(method = "removeEntityFromWorld", at = @At("HEAD"))
   private void gale$removed(int id, CallbackInfoReturnable<Entity> cir) {
      EngineHooks.onEntityRemoved(id);
   }
}
