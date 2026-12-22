package settingdust.erratum.test;

import net.minecraft.gametest.framework.GameTestHelper;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import net.minecraft.resources.FileToIdConverter;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.Logger;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.Property;

import java.util.HashMap;

public final class ErratumFabricGameTests {
    @GameTest
    public void nestedError(GameTestHelper helper) {
        CodecCases.nestedError(helper);
    }

    @GameTest
    public void missingField(GameTestHelper helper) {
        CodecCases.missingField(helper);
    }

    @GameTest
    public void validInput(GameTestHelper helper) {
        CodecCases.validInput(helper);
    }

    @GameTest
    public void datapackSource(GameTestHelper helper) {
        var resources = helper.getLevel().getServer().getResourceManager();
        var file = Identifier.fromNamespaceAndPath("erratum_test", "erratum_cases/invalid.json");
        String pack = resources.getResource(file).orElseThrow().sourcePackId();
        var messages = new StringBuffer();
        var logger = (Logger) LogManager.getLogger(SimpleJsonResourceReloadListener.class);
        var capture = new AbstractAppender("ErratumTest", null, null, false, Property.EMPTY_ARRAY) {
            @Override public void append(LogEvent event) {
                messages.append(event.getMessage().getFormattedMessage());
            }
        };
        var values = new HashMap<Identifier, Integer>();
        capture.start();
        logger.addAppender(capture);
        try {
            SimpleJsonResourceReloadListener.scanDirectory(resources, FileToIdConverter.json("erratum_cases"),
                    JsonOps.INSTANCE, Codec.INT.fieldOf("count").codec(), values);
        } finally {
            logger.removeAppender(capture);
            capture.stop();
        }
        String expected = "[Erratum] pack=" + pack + " file=data/erratum_test/erratum_cases/invalid.json"
                + " | [Erratum] $.count expected integer, got " + new com.google.gson.JsonPrimitive("bad");
        helper.assertTrue(messages.indexOf(expected) >= 0, "Expected " + expected + " in " + messages);
        helper.assertTrue(values.size() == 1 && Integer.valueOf(7).equals(values.get(
                Identifier.fromNamespaceAndPath("erratum_test", "valid"))), values.toString());
        helper.succeed();
    }
}
