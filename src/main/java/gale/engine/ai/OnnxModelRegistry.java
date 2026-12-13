package gale.engine.ai;

import gale.engine.settings.StringValue;
import java.io.File;
import java.util.Collections;
import java.util.List;

/**
 * KillAura's list of ONNX rotation models. Gale does not bundle the ONNX runtime, so no model is offered and KillAura's
 * "AIModel" stays on None.
 */
public final class OnnxModelRegistry {
   private File modelsDir = new File("galemod/engine/ai");

   public OnnxModelRegistry(StringValue setting) {
   }

   public List getModelNames() {
      return Collections.emptyList();
   }

   public File getModelFile(String name) {
      return null;
   }

   public void setModelsDirectory(File file) {
      this.modelsDir = file;
   }

   public void refresh() {
   }

   public File getModelsDir() {
      return this.modelsDir;
   }

   public File getNormalizationFile(String name) {
      return null;
   }
}
