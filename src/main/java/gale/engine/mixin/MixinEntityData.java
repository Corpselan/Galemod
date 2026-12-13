package gale.engine.mixin;

import gale.engine.vanilla.EntityData;
import gale.engine.vanilla.IEngineEntity;
import net.minecraft.entity.Entity;
import net.minecraft.util.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Augustus's extra Entity state ({@link AugData}) and its position history (every setPosition / teleport). */
@Mixin(Entity.class)
public abstract class MixinEntityData implements IEngineEntity {
   @Unique
   private EntityData gale$data;

   @Override
   public EntityData gale$data() {
      EntityData data = this.gale$data;
      if (data == null) {
         data = new EntityData((Entity)(Object)this);
         this.gale$data = data;
      }

      return data;
   }

   @Inject(method = "setPosition", at = @At("HEAD"))
   private void gale$historySetPosition(double x, double y, double z, CallbackInfo ci) {
      this.gale$data().positionHistory.add(new Vec3(x, y, z));
   }

   @Inject(method = "setLocationAndAngles", at = @At("HEAD"))
   private void gale$historyLocationAndAngles(double x, double y, double z, float yaw, float pitch, CallbackInfo ci) {
      this.gale$data().positionHistory.add(new Vec3(x, y, z));
   }

   @Inject(method = "setPositionAndRotation", at = @At("HEAD"))
   private void gale$historyPositionAndRotation(double x, double y, double z, float yaw, float pitch, CallbackInfo ci) {
      this.gale$data().positionHistory.add(new Vec3(x, y, z));
   }

   @Inject(method = "resetPositionToBB", at = @At("TAIL"))
   private void gale$historyResetToBB(CallbackInfo ci) {
      Entity self = (Entity)(Object)this;
      this.gale$data().positionHistory.add(new Vec3(self.posX, self.posY, self.posZ));
   }
}
