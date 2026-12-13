package gale.engine.config;

import gale.engine.utils.UnaryFunction;
import com.google.gson.JsonElement;

public interface FeatureConfigSerializer {
   JsonElement serialize(UnaryFunction unaryFunction);

   boolean deserialize(JsonElement elem, boolean flag, UnaryFunction unaryFunction);
}
