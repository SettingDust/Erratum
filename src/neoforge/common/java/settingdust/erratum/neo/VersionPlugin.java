package settingdust.erratum.neo;

import java.util.List;
import java.util.Set;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/** Select before Mixin resolves any version-specific Minecraft classes. */
public final class VersionPlugin implements IMixinConfigPlugin {
    private static String gameVersion() {
        try {
            Class<?> loader = Class.forName("net.neoforged.fml.loading.FMLLoader");
            Object info;
            try {
                info = loader.getMethod("versionInfo").invoke(null);
            } catch (NoSuchMethodException newerFml) {
                Object current = loader.getMethod("getCurrent").invoke(null);
                info = loader.getMethod("getVersionInfo").invoke(current);
            }
            return (String) info.getClass().getMethod("mcVersion").invoke(info);
        } catch (ReflectiveOperationException failure) {
            throw new IllegalStateException("Erratum could not determine the NeoForge game version", failure);
        }
    }

    public static List<String> mixinsFor(String version) {
        String group = switch (version) {
            case "1.21", "1.21.1" -> "v210";
            case "1.21.2", "1.21.3" -> "v212";
            case "1.21.4", "1.21.5" -> "v214";
            case "1.21.6", "1.21.7", "1.21.8", "1.21.9", "1.21.10" -> "v216";
            case "1.21.11" -> "v2111";
            case "26.1", "26.1.1", "26.1.2", "26.2" -> "v261";
            case "26.3", "26.4" -> "v263";
            default -> throw new IllegalArgumentException("Unsupported Minecraft version " + version);
        };
        return List.of("FieldDecoderMixin", "OptionalFieldCodecMixin", "ListMixin",
            "RegistryDataLoaderMixin", "JsonReloadMixin").stream().map(name -> group + "." + name).toList();
    }

    @Override public List<String> getMixins() { return mixinsFor(gameVersion()); }
    @Override public void onLoad(String mixinPackage) {}
    @Override public String getRefMapperConfig() { return null; }
    @Override public boolean shouldApplyMixin(String target, String mixin) { return true; }
    @Override public void acceptTargets(Set<String> mine, Set<String> others) {}
    @Override public void preApply(String name, ClassNode node, String mixin, IMixinInfo info) {}
    @Override public void postApply(String name, ClassNode node, String mixin, IMixinInfo info) {}
}
