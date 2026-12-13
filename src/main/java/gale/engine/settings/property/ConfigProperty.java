package gale.engine.settings.property;

import gale.engine.config.NamedConfigComponent;
import gale.engine.utils.UnaryFunction;
import com.google.gson.JsonObject;
import gale.engine.modules.FeatureBase;

public interface ConfigProperty extends NamedConfigComponent {
   FeatureBase getFeatureBase();

   void deserialize(ConfigSerializerProvider configSerializerProvider, JsonObject json, boolean flag, UnaryFunction unaryFunction);

   JsonObject serialize(ConfigSerializerProvider configSerializerProvider, JsonObject json, UnaryFunction unaryFunction);

   void setFeatureBase(FeatureBase featureBase);
}
