package settingdust.erratum.neo;

import net.neoforged.fml.loading.LoadingModList;

public final class NeoForgeVersionProvider implements MinecraftVersionProvider {
    @Override
    public String minecraftVersion() {
        // Mixin plugins run before the runtime ModList is available.
        return LoadingModList.get().getModFileById("minecraft")
                .getMods().get(0).getVersion().toString();
    }
}
