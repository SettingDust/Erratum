package settingdust.erratum.neo;

import java.lang.module.ModuleDescriptor.Version;

/** Inclusive release bounds shared by Gradle and the early NeoForge plugin. */
public enum MinecraftVersion {
    V1201("1.20.1", "1.20.1"),
    V1210("1.21", "1.21.1"),
    V1212("1.21.2", "1.21.3"),
    V1214("1.21.4", "1.21.5"),
    V1216("1.21.6", "1.21.10"),
    V12111("1.21.11", "1.21.11"),
    V26_1("26.1", "26.2"),
    V26_3("26.3", "26.4.1");

    public final String first;
    public final String last;

    MinecraftVersion(String first, String last) {
        this.first = first;
        this.last = last;
    }

    public boolean matches(String name) {
        if (!name.matches("[0-9]+(?:[.][0-9]+)*")) return false;
        Version version = Version.parse(name);
        return version.compareTo(Version.parse(first)) >= 0 && version.compareTo(Version.parse(last)) <= 0;
    }

    public static MinecraftVersion of(String name) {
        MinecraftVersion found = null;
        for (MinecraftVersion candidate : values()) {
            if (!candidate.matches(name)) continue;
            if (found != null) throw new IllegalStateException("Overlapping versions for " + name);
            found = candidate;
        }
        if (found == null) throw new IllegalArgumentException("Unsupported Minecraft version " + name);
        return found;
    }
}
