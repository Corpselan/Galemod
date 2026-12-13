package gale.engine.settings.property;

import gale.engine.settings.property.codec.JsonPropertyCodec;
import gale.engine.utils.UnaryFunction;
import com.google.gson.JsonObject;
import gale.engine.modules.FeatureBase;

public class BooleanProperty extends AbstractConfigProperty {
   private static int[] controlFlowState;

   public BooleanProperty(FeatureBase featureBase2, String str, Boolean bool) {
       super(featureBase2, str, bool);
   }

   public void deserialize(ConfigSerializerProvider configSerializerProvider, JsonObject json, boolean flag, UnaryFunction unaryFunction) {
      this.applyValue(configSerializerProvider.getBooleanCodec().read(this.getName(), flag ? (Boolean)this.getDefaultValue() : (Boolean)this.getValue(), json));
   }

   @Override
   public JsonObject serialize(ConfigSerializerProvider configSerializerProvider, JsonObject json, UnaryFunction unaryFunction) {
      super.serialize(configSerializerProvider, json, unaryFunction);
      configSerializerProvider.getBooleanCodec().write(this.getName(), this.getValue(), json);
      return json;
   }

   public BooleanProperty(FeatureBase featureBase2, String str, Boolean bool, Boolean bool2) {
       super(featureBase2, str, bool, bool2);
   }

   public static void setControlFlowState(int[] ints) {
      controlFlowState = ints;
   }

   public static int[] getControlFlowState() {
      return controlFlowState;
   }

   static {
      if (getControlFlowState() == null) {
         setControlFlowState(new int[4]);
      }
   }
}
