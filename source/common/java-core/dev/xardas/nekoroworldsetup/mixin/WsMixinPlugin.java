package dev.xardas.nekoroworldsetup.mixin;

import java.util.List;
import java.util.Set;

import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/**
 * Adds the mixins into other mods only when those mods are installed. Listing them in the JSON would make Mixin look
 * for the missing classes and write warnings into the log. Looks for the class file, which works on both loaders
 * before any mod is loaded.
 */
public final class WsMixinPlugin implements IMixinConfigPlugin {
    private static boolean present(String className) {
        return WsMixinPlugin.class.getClassLoader().getResource(className.replace('.', '/') + ".class") != null;
    }

    @Override
    public List<String> getMixins() {
        return present("com.dtteam.dynamictrees.block.leaves.DynamicLeavesBlock") ? List.of("DynamicLeavesSnowMixin") : List.of();
    }

    @Override public void onLoad(String mixinPackage) { }
    @Override public String getRefMapperConfig() { return null; }
    @Override public boolean shouldApplyMixin(String targetClassName, String mixinClassName) { return true; }
    @Override public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) { }
    @Override public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) { }
    @Override public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) { }
}
