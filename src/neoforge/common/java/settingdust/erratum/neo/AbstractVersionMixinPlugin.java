package settingdust.erratum.neo;

import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;
import org.spongepowered.asm.service.MixinService;
import org.spongepowered.asm.util.Annotations;

public abstract class AbstractVersionMixinPlugin implements IMixinConfigPlugin {
    private final RequiresMinecraft group = getClass().getDeclaredAnnotation(RequiresMinecraft.class);

    protected abstract String minecraftVersion();

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        String version = minecraftVersion();
        if (group != null && Arrays.stream(group.value()).noneMatch(v -> v.matches(version))) {
            return false;
        }

        var rule = Annotations.getVisible(readMixin(mixinClassName), RequiresMinecraft.class);
        if (rule == null) return true;
        List<String[]> values = Annotations.getValue(rule, "value");
        for (String[] entry : values) {
            if (entry.length != 2 || !Type.getDescriptor(MinecraftVersion.class).equals(entry[0])) {
                throw new IllegalStateException("Invalid @RequiresMinecraft on " + mixinClassName);
            }
            if (MinecraftVersion.valueOf(entry[1]).matches(version)) return true;
        }
        return false;
    }

    protected ClassNode readMixin(String name) {
        try {
            return MixinService.getService().getBytecodeProvider().getClassNode(name);
        } catch (ClassNotFoundException | IOException e) {
            throw new IllegalStateException("Cannot read Mixin " + name, e);
        }
    }

    @Override public void onLoad(String mixinPackage) {}
    @Override public String getRefMapperConfig() { return null; }
    @Override public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {}
    @Override public List<String> getMixins() { return null; }
    @Override public void preApply(String target, ClassNode node, String mixin, IMixinInfo info) {}
    @Override public void postApply(String target, ClassNode node, String mixin, IMixinInfo info) {}
}
