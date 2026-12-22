package settingdust.erratum.test;

import com.mojang.serialization.Codec;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.resources.RegistryDataLoader;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.Logger;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Property;

import java.util.List;

@Mod("erratum_test")
@GameTestHolder("erratum_test")
@PrefixGameTestTemplate(false)
public final class ErratumGameTests {
    @GameTest(template = "empty")
    public static void registryErrors(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var resources = server.getResourceManager();
        var key = ResourceKey.<List<Integer>>createRegistryKey(new ResourceLocation("erratum_test", "cases"));
        var codec = Codec.INT.fieldOf("count").codec().listOf().fieldOf("items").codec();
        var registry = new RegistryDataLoader.RegistryData<>(key, codec);
        var messages = new StringBuffer();
        var logger = (Logger) LogManager.getLogger(RegistryDataLoader.class);
        var capture = new AbstractAppender("ErratumTest", null, null, false, Property.EMPTY_ARRAY) {
            @Override public void append(LogEvent event) {
                messages.append(event.getMessage().getFormattedMessage());
            }
        };
        capture.start();
        logger.addAppender(capture);
        try {
            RegistryDataLoader.load(resources, server.registryAccess(), List.of(registry));
            helper.fail("Broken registry entries were accepted");
        } catch (IllegalStateException expected) {
            for (String name : List.of("nested", "missing")) {
                String path = "erratum_test/cases/" + name + ".json";
                var file = new ResourceLocation("erratum_test", path);
                String pack = resources.getResource(file).orElseThrow().sourcePackId();
                String location = "[Erratum] pack=" + pack + " file=data/erratum_test/" + path;
                helper.assertTrue(messages.indexOf(location) >= 0, location + " absent in " + messages);
            }
            helper.assertTrue(messages.indexOf("$.items[1].count expected number, got " + new com.google.gson.JsonPrimitive("bad")) >= 0, messages.toString());
            helper.assertTrue(messages.indexOf("$.items[0].count expected a valid value (see codec error), got <missing>") >= 0, messages.toString());
        } finally {
            logger.removeAppender(capture);
            capture.stop();
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void validInput(GameTestHelper helper) {
        CodecCases.validInput(helper);
    }
}
