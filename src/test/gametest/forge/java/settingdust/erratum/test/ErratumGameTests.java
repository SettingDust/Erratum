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
                messages.append(event.getMessage().getFormattedMessage()).append('\n');
            }
        };
        capture.start();
        logger.addAppender(capture);
        try {
            RegistryDataLoader.load(resources, server.registryAccess(), List.of(registry));
            helper.fail("Broken registry entries were accepted");
        } catch (IllegalStateException expected) {
            for (var entry : RegistryErrors.CASES.entrySet()) {
                String path = "erratum_test/cases/" + entry.getKey() + ".json";
                var file = new ResourceLocation("erratum_test", path);
                String pack = resources.getResource(file).orElseThrow().sourcePackId();
                String location = "[Erratum] pack=" + pack + " file=data/erratum_test/" + path;
                String diagnostic = location + " | [Erratum] " + entry.getValue();
                helper.assertTrue(messages.toString().lines().anyMatch(line -> line.endsWith(diagnostic)),
                        diagnostic + " absent in " + messages);
            }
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
