package settingdust.erratum;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.fabricmc.loader.api.metadata.version.VersionPredicate;
import net.fabricmc.loader.api.Version;
import settingdust.erratum.neo.VersionPlugin;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.jar.JarFile;
import java.util.jar.JarInputStream;

public final class ArchiveTest {
    public static void main(String[] args) throws Exception {
        Path file = Path.of(args[0]);
        try (var siblings = Files.list(file.getParent())) {
            require(siblings.filter(p -> p.toString().endsWith(".jar")).count() == 1, "Expected one release JAR");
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
            require("erratum.forge.mixins.json".equals(jar.getManifest().getMainAttributes().getValue("MixinConfigs")), "Forge manifest");
            require(paths.contains("erratum.neo.mixins.json") && paths.contains("erratum.forge.mixins.json"), "Mixin configs");
            var ranges = new HashMap<String, VersionPredicate>();
            var fabric = JsonParser.parseReader(new InputStreamReader(jar.getInputStream(jar.getJarEntry("fabric.mod.json")), StandardCharsets.UTF_8)).getAsJsonObject();
            for (var member : fabric.getAsJsonArray("jars")) {
                String path = member.getAsJsonObject().get("file").getAsString();
                try (var nested = new JarInputStream(jar.getInputStream(jar.getJarEntry(path)))) {
                    for (var child = nested.getNextJarEntry(); child != null; child = nested.getNextJarEntry()) {
                        if (!child.getName().equals("fabric.mod.json")) continue;
                        JsonObject meta = JsonParser.parseReader(new InputStreamReader(nested, StandardCharsets.UTF_8)).getAsJsonObject();
                        require(meta.get("id").getAsString().equals("erratum"), path);
                        ranges.put(path, VersionPredicate.parse(meta.getAsJsonObject("depends").get("minecraft").getAsString()));
                    }
                }
            }
            require(ranges.size() == 8, "Fabric members");
            for (String game : ("1.20.1 1.21 1.21.1 1.21.2 1.21.3 1.21.4 1.21.5 1.21.6 1.21.7 1.21.8 "
                    + "1.21.9 1.21.10 1.21.11 26.1 26.1.1 26.1.2 26.2 26.3 26.4").split(" ")) {
                var version = Version.parse(game);
                var selected = ranges.entrySet().stream().filter(e -> e.getValue().test(version)).toList();
                require(selected.size() == 1, game);
                if (game.equals("1.20.1")) continue;
                var mixins = VersionPlugin.mixinsFor(game);
                require(mixins.size() == 5, game);
                for (String mixin : mixins) {
                    String group = mixin.substring(1, mixin.indexOf('.'));
                    require(selected.get(0).getKey().replace(".", "").endsWith("-" + group + "jar"), game);
                    require(paths.contains("settingdust/erratum/neo/mixin/" + mixin.replace('.', '/') + ".class"), mixin);
                }
            }
        }
    }

    private static void require(boolean condition, String detail) {
        if (!condition) throw new AssertionError(detail);
    }
}
