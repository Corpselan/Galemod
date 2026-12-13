package gale.easy.boot;

import net.minecraft.launchwrapper.Launch;
import org.spongepowered.asm.lib.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Gale's mixin config plugin, used only for its timing: Mixin loads it as the game boots, before Minecraft's classes
 * load. That is when the scripts' hooks are read and {@link HookTransformer} joins the class loader's transformers.
 */
public final class ScriptBootPlugin implements IMixinConfigPlugin {
    private static boolean installed;

    @Override
    public void onLoad(String mixinPackage) {
        if (installed) return;
        installed = true;
        try {
            ScriptHooks.boot();
            if (ScriptHooks.keys().isEmpty()) return;
            // hooks into classes that are already loaded can only apply from the next start
            try {
                java.lang.reflect.Field f = Launch.classLoader.getClass().getDeclaredField("cachedClasses");
                f.setAccessible(true);
                Map<?, ?> loaded = (Map<?, ?>) f.get(Launch.classLoader);
                for (String key : ScriptHooks.keys()) {
                    String cls = key.substring(0, key.indexOf('#'));
                    if (loaded.containsKey(cls)) ScriptHooks.TOO_LATE.add(cls);
                }
            } catch (Throwable ignored) { }
            // Mixin calls this while the class loader is going through its transformers: adding to that list now would
            // break the loop, so the loader gets a new list with ours at the end (after Forge's deobfuscation)
            HookTransformer transformer = new HookTransformer();
            transformer.warmUp();
            java.lang.reflect.Field list = net.minecraft.launchwrapper.LaunchClassLoader.class.getDeclaredField("transformers");
            list.setAccessible(true);
            @SuppressWarnings("unchecked")
            java.util.List<net.minecraft.launchwrapper.IClassTransformer> old = (java.util.List<net.minecraft.launchwrapper.IClassTransformer>) list.get(Launch.classLoader);
            java.util.List<net.minecraft.launchwrapper.IClassTransformer> copy = new java.util.ArrayList<>(old);
            copy.add(transformer);
            list.set(Launch.classLoader, copy);
            System.out.println("[Gale] script hooks installed: " + ScriptHooks.keys().size());
        } catch (Throwable t) {
            System.err.println("[Gale] script hooks could not be installed: " + t);
        }
    }

    @Override public String getRefMapperConfig() { return null; }

    @Override public boolean shouldApplyMixin(String targetClassName, String mixinClassName) { return true; }

    @Override public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) { }

    @Override public List<String> getMixins() { return null; }

    @Override public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) { }

    @Override public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) { }
}
