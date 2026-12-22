package settingdust.erratum.neo;

/** FML changed its version API across the supported NeoForge releases. */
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
        static final String MINECRAFT = readMinecraftVersion();
    }

    private static String readMinecraftVersion() {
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
}
