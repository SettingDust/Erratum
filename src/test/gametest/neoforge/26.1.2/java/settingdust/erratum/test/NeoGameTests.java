package settingdust.erratum.test;

import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTestHelper;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.Logger;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Property;

import java.util.HashMap;


@Mod("erratum_test")
public final class NeoGameTests {
    public NeoGameTests(IEventBus bus) {
        var functions = DeferredRegister.create(Registries.TEST_FUNCTION, "erratum_test");
        functions.register("nested_error", () -> helper -> scan(helper, "nested",
                "$.items[1].count expected number, got \"bad\"", "Not a number"));
        functions.register("missing_field", () -> helper -> scan(helper, "missing",
                "$.items[0].count expected a valid value (see codec error), got <missing>", "No key count"));
        functions.register("valid_input", () -> CodecCases::validInput);
        functions.register(bus);
    }

    private static void scan(GameTestHelper helper, String directory, String path, String reason) {
        var resources = helper.getLevel().getServer().getResourceManager();
        var file = Identifier.fromNamespaceAndPath("erratum_test", directory + "/invalid.json");
        String pack = resources.getResource(file).orElseThrow().sourcePackId();
        var messages = new StringBuffer();
        var logger = (Logger) LogManager.getLogger(SimpleJsonResourceReloadListener.class);
        var capture = new AbstractAppender("ErratumTest", null, null, false, Property.EMPTY_ARRAY) {
            @Override public void append(LogEvent event) {
                messages.append(event.getMessage().getFormattedMessage());
            }
        };
        var values = new HashMap<Identifier, java.util.List<Integer>>();
        capture.start();
        logger.addAppender(capture);
        try {
            SimpleJsonResourceReloadListener.scanDirectory(resources, FileToIdConverter.json(directory),
                    JsonOps.INSTANCE, Codec.INT.fieldOf("count").codec().listOf().fieldOf("items").codec(), values);
        } finally {
            logger.removeAppender(capture);
            capture.stop();
        }
        String expected = "[Erratum] pack=" + pack + " file=data/erratum_test/" + directory
                + "/invalid.json | [Erratum] " + path;
        helper.assertTrue(messages.indexOf(expected) >= 0 && messages.indexOf(reason) >= 0, messages.toString());
        helper.assertTrue(values.size() == 1 && java.util.List.of(7).equals(values.get(
                Identifier.fromNamespaceAndPath("erratum_test", "valid"))), values.toString());
        helper.succeed();
    }
}
