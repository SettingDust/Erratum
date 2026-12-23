package settingdust.erratum.neo;

import java.util.ServiceLoader;

public class VersionPlugin extends AbstractVersionMixinPlugin {
    @Override
    public void onLoad(String mixinPackage) {
        MinecraftVersion.of(minecraftVersion());
    }

    @Override
    protected String minecraftVersion() {
        return FmlVersion.MINECRAFT;
    }

    private static final class FmlVersion {
        static final String MINECRAFT = load();

        private static String load() {
            var providers = ServiceLoader.load(MinecraftVersionProvider.class, VersionPlugin.class.getClassLoader()).iterator();
            if (!providers.hasNext()) throw new IllegalStateException("Missing Erratum Minecraft version provider");
            var provider = providers.next();
            if (providers.hasNext()) throw new IllegalStateException("Multiple Erratum Minecraft version providers");
            return provider.minecraftVersion();
        }
    }
}
