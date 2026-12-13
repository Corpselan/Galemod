package gale.engine.settings.property.codec;


import gale.engine.settings.property.serializer.GsonConfigSerializerProvider;
public interface JsonCodecRegistryHolder {
   GsonConfigSerializerProvider GSON_SERIALIZER_PROVIDER = new GsonConfigSerializerProvider();
}
