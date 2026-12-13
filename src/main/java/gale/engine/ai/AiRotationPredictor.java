package gale.engine.ai;

import gale.rotation.Rotation;
import java.io.File;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.entity.EntityLivingBase;

/** KillAura's ONNX rotation model. Not available in Gale (no ONNX runtime): never ready, predicts nothing. */
public final class AiRotationPredictor {
   public AiRotationPredictor(File modelFile, File normalizationFile) {
   }

   public boolean isReady() {
      return false;
   }

   public Rotation predict(EntityPlayerSP player, EntityLivingBase target) {
      return null;
   }

   public String getLoadError() {
      return "the ONNX runtime is not part of Gale";
   }

   public void reset() {
   }

   public void close() {
   }

   public void recordRotationDelta(float yaw, float pitch) {
   }

   public void syncTarget(EntityLivingBase target) {
   }
}
