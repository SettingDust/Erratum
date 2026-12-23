package settingdust.erratum;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.metadata.version.VersionPredicate;
import net.fabricmc.loader.api.Version;
import settingdust.erratum.neo.VersionPlugin;
import settingdust.erratum.neo.MinecraftVersionProvider;
import settingdust.erratum.neo.NeoForgeVersionProvider;
import settingdust.erratum.neo.MinecraftVersion;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.tree.ClassNode;
import java.util.Set;

import java.io.ByteArrayInputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.jar.JarFile;
import java.util.jar.JarInputStream;

public final class ArchiveTest {
    private static final String FABRIC_ICON = "assets/erratum/erratum-64.png";
    private static final String FORGE_ICON = "assets/erratum/erratum-512.png";

    public static void main(String[] args) throws Exception {
        Path file = Path.of(args[0]);
        var providers = java.util.ServiceLoader.load(MinecraftVersionProvider.class, VersionPlugin.class.getClassLoader())
                .stream().map(java.util.ServiceLoader.Provider::type).toList();
        require(providers.equals(java.util.List.of(NeoForgeVersionProvider.class)), "Version providers: " + providers);
        var targets = new HashMap<MinecraftVersion, Path>();
        for (int i = 1; i < args.length; i += 2) {
            var family = MinecraftVersion.valueOf(args[i]);
            require(targets.put(family, Path.of(args[i + 1])) == null, "Duplicate NeoForge target for " + family);
        }
        try (var archive = new JarInputStream(Files.newInputStream(file))) {
            checkReleaseEntries(archive, file.toString());
        }
        try (var jar = new JarFile(file.toFile())) {
            var paths = new HashSet<String>();
            for (var entry : jar.stream().toList()) {
                require(paths.add(entry.getName()), entry.getName());
                if (entry.getName().endsWith(".class")) {
                    byte[] header = jar.getInputStream(entry).readNBytes(8);
                    require(Byte.toUnsignedInt(header[7]) <= 61, entry.getName());
                }
            }
            require(paths.contains("META-INF/mods.toml") && paths.contains("META-INF/neoforge.mods.toml"), "Missing FML metadata");
            require(jar.getManifest().getMainAttributes().getValue("MixinConfigs") == null, "Forge mixins on outer JAR");
            var container = new String(jar.getInputStream(jar.getJarEntry("META-INF/mods.toml")).readAllBytes(),
                StandardCharsets.UTF_8);
            require(container.contains("modLoader=\"lowcodefml\"") && container.contains("modId=\"erratum_container\"")
                && !container.contains("${"), "Invalid Forge container");
            var neoMetadata = new String(jar.getInputStream(jar.getJarEntry("META-INF/neoforge.mods.toml")).readAllBytes(),
                    StandardCharsets.UTF_8);
            require(neoMetadata.contains("modId = \"preloading_tricks\""), "Missing Preloading Tricks dependency");
            int mods = neoMetadata.indexOf("[[mods]]");
            require(mods >= 0 && neoMetadata.substring(mods).contains("iconFile = \"" + FORGE_ICON + "\""),
                    "Missing NeoForge iconFile");
            require(paths.contains(FORGE_ICON) && paths.contains(FABRIC_ICON), "Missing container icons");
            checkLogo(container);
            checkLogo(neoMetadata);
            require(paths.contains("erratum.neo.mixins.json") && !paths.contains("erratum.forge.mixins.json"), "Mixin isolation");
            var index = jar.getJarEntry("META-INF/jarjar/metadata.json");
            var members = JsonParser.parseReader(new InputStreamReader(jar.getInputStream(index), StandardCharsets.UTF_8))
                    .getAsJsonObject().getAsJsonArray("jars");
            require(members.size() == 1, "Expected only the LexForge bundle in outer JarJar");
            String forge = members.get(0).getAsJsonObject().get("path").getAsString();
            try (var nested = new JarInputStream(jar.getInputStream(jar.getJarEntry(forge)))) {
                var manifest = nested.getManifest().getMainAttributes();
                require("LexForge".equals(manifest.getValue("ForgeVariant")), "Missing LexForge marker");
                require("erratum.forge.mixins.json".equals(manifest.getValue("MixinConfigs")), "Forge manifest");
                var entries = new HashSet<String>();
                for (var entry = nested.getNextJarEntry(); entry != null; entry = nested.getNextJarEntry()) {
                    entries.add(entry.getName());
                    if (entry.getName().equals("META-INF/mods.toml")) {
                        checkLogo(new String(nested.readAllBytes(), StandardCharsets.UTF_8));
                    }
                }
                require(entries.contains("META-INF/mods.toml") && entries.contains("erratum.forge.mixins.json"), forge);
                require(entries.contains(FORGE_ICON), forge);
                require(entries.contains("META-INF/jarjar/metadata.json")
                        && entries.stream().anyMatch(name -> name.startsWith("META-INF/jars/mixinextras-forge-")), forge);
            }
            var mixins = new HashMap<String, ClassNode>();
            var registered = new HashSet<String>();
            for (String line : neoMetadata.lines().map(String::trim).toList()) {
                if (!line.startsWith("config = ")) continue;
                String config = JsonParser.parseString(line.substring("config = ".length())).getAsString();
                require(paths.contains(config) && registered.add(config), "Missing or duplicate config " + config);
                try (var input = jar.getInputStream(jar.getJarEntry(config))) {
                    var json = JsonParser.parseReader(new InputStreamReader(input, StandardCharsets.UTF_8)).getAsJsonObject();
                    require(json.get("plugin").getAsString().equals(VersionPlugin.class.getName()), config);
                    for (var entry : json.getAsJsonArray("mixins")) {
                        String name = json.get("package").getAsString() + "." + entry.getAsString();
                        var node = new ClassNode();
                        try (var stream = jar.getInputStream(jar.getJarEntry(name.replace('.', '/') + ".class"))) {
                            new ClassReader(stream).accept(node, ClassReader.SKIP_CODE);
                            require(node.visibleAnnotations != null && node.visibleAnnotations.stream().anyMatch(a ->
                                    a.desc.equals("Lsettingdust/erratum/neo/RequiresMinecraft;")), "Missing scope on " + name);
                        }
                        require(mixins.put(name, node) == null, "Duplicate Mixin " + name);
                    }
                }
            }
            for (String path : paths) {
                if (path.endsWith(".mixins.json")) require(registered.contains(path), "Unregistered " + path);
            }
            var used = new HashSet<String>();
            var ranges = new HashMap<String, VersionPredicate>();
            var fabric = JsonParser.parseReader(new InputStreamReader(jar.getInputStream(jar.getJarEntry("fabric.mod.json")), StandardCharsets.UTF_8)).getAsJsonObject();
            require(FABRIC_ICON.equals(fabric.get("icon").getAsString()), "Fabric container icon");
            for (var member : fabric.getAsJsonArray("jars")) {
                String path = member.getAsJsonObject().get("file").getAsString();
                try (var nested = new JarInputStream(jar.getInputStream(jar.getJarEntry(path)))) {
                    boolean iconFound = false;
                    for (var child = nested.getNextJarEntry(); child != null; child = nested.getNextJarEntry()) {
                        if (child.getName().equals(FABRIC_ICON)) iconFound = true;
                        if (!child.getName().equals("fabric.mod.json")) continue;
                        JsonObject meta = JsonParser.parseReader(new InputStreamReader(nested, StandardCharsets.UTF_8)).getAsJsonObject();
                        require(meta.get("id").getAsString().equals("erratum"), path);
                        require(FABRIC_ICON.equals(meta.get("icon").getAsString()), path);
                        ranges.put(path, VersionPredicate.parse(meta.getAsJsonObject("depends").get("minecraft").getAsString()));
                    }
                    require(iconFound, "Missing Fabric icon in " + path);
                }
            }
            require(ranges.size() == 8, "Fabric members");
            for (String game : ("1.20.1 1.21 1.21.1 1.21.2 1.21.3 1.21.4 1.21.5 1.21.6 1.21.7 1.21.8 "
                    + "1.21.9 1.21.10 1.21.11 26.1 26.1.1 26.1.2 26.2 26.3 26.4 26.4.1").split(" ")) {
                var version = Version.parse(game);
                require(ranges.values().stream().filter(range -> range.test(version)).count() == 1, game);
                if (game.equals("1.20.1")) continue;
                pluginFor(game).onLoad("settingdust.erratum.neo");
                Path classes = targets.get(MinecraftVersion.of(game));
                require(classes != null, "Missing NeoForge target for " + game);
                var plugin = new VersionPlugin() {
                    @Override protected String minecraftVersion() { return game; }
                    @Override protected ClassNode readMixin(String name) { return mixins.get(name); }
                };
                var active = new HashSet<String>();
                for (String name : mixins.keySet()) {
                    boolean applies = plugin.shouldApplyMixin("", name);
                    boolean compiled = Files.exists(classes.resolve(name.replace('.', '/') + ".class"));
                    require(applies == compiled, game + " mismatched selection for " + name);
                    if (!applies) continue;
                    used.add(name);
                    require(active.add(name.substring(name.lastIndexOf('.') + 1)), game + " duplicate " + name);
                }
                require(active.equals(Set.of("FieldDecoderMixin", "OptionalFieldCodecMixin", "ListMixin",
                    "RegistryDataLoaderMixin", "JsonReloadMixin")), game + " " + active);
            }
            require(used.equals(mixins.keySet()), "Unreachable NeoForge mixins");
            for (String unsupported : Set.of("1.20.2", "1.21.12", "26.4.2", "26.5", "26.3-pre1")) {
                for (var family : MinecraftVersion.values()) require(!family.matches(unsupported), unsupported);
                try {
                    pluginFor(unsupported).onLoad("settingdust.erratum.neo");
                    throw new AssertionError("Plugin accepted " + unsupported);
                } catch (IllegalArgumentException expected) {
                    require(expected.getMessage().contains(unsupported), expected.toString());
                }
            }
        }
    }

    private static VersionPlugin pluginFor(String game) {
        return new VersionPlugin() {
            @Override protected String minecraftVersion() { return game; }
        };
    }

    private static void checkReleaseEntries(JarInputStream jar, String archive) throws Exception {
        for (var entry = jar.getNextJarEntry(); entry != null; entry = jar.getNextJarEntry()) {
            String path = entry.getName().toLowerCase(Locale.ROOT);
            String origin = archive + "!/" + entry.getName();
            require(!path.contains("erratum_test") && !path.contains("settingdust/erratum/test/")
                    && !path.contains("gametest") && !path.endsWith("empty.snbt") && !path.contains(".tmpdir")
                    && !path.endsWith("diagnosticstest.class") && !path.endsWith("archivetest.class"), origin);
            require(!path.endsWith(".tmp") && !path.endsWith(".temp") && !path.endsWith(".bak")
                    && !path.endsWith(".swp") && !path.endsWith("~") && !path.endsWith(".orig"), origin);
            if (path.endsWith(".jar")) {
                try (var nested = new JarInputStream(new ByteArrayInputStream(jar.readAllBytes()))) {
                    checkReleaseEntries(nested, origin);
                }
            }
        }
    }

    private static void checkLogo(String metadata) {
        require(metadata.lines().map(line -> line.replace(" ", ""))
                .anyMatch(line -> line.equals("logoFile=\"" + FORGE_ICON + "\"")), "Missing logoFile in " + metadata);
    }

    private static void require(boolean condition, String detail) {
        if (!condition) throw new AssertionError(detail);
    }
}
