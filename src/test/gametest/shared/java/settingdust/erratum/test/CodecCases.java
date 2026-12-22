package settingdust.erratum.test;

import com.google.gson.JsonParser;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import net.minecraft.gametest.framework.GameTestHelper;

final class CodecCases {
    private static final Codec<Integer> COUNT = Codec.INT.fieldOf("count").codec();
    private CodecCases() {}

    static void nestedError(GameTestHelper helper) {
        var input = JsonParser.parseString("{\"items\":[{\"count\":7},{\"count\":\"bad\"}]}");
        var result = COUNT.listOf().fieldOf("items").codec().parse(JsonOps.INSTANCE, input);
        // Error messages can be materialized after the caller has reused the input.
        input.getAsJsonObject().getAsJsonArray("items").get(1).getAsJsonObject().addProperty("count", 7);
        String message = result.error().orElseThrow().message();
        helper.assertTrue(message.contains("[Erratum] $.items[1].count expected integer, got \"bad\""), message);
        helper.assertTrue(message.contains("Not a number"), message);

        var numbers = Codec.INT.listOf().fieldOf("items").codec();
        var literal = "text; [Erratum] $.fake expected number, got X | tail";
        var mixed = JsonParser.parseString("{\"items\":[null,\"" + literal + "\"]}");
        String errors = numbers.parse(JsonOps.INSTANCE, mixed).error().orElseThrow().message();
        helper.assertTrue(errors.contains("$.items[0] expected integer, got null"), errors);
        helper.assertTrue(errors.contains("$.items[1] expected integer"), errors);
        helper.assertTrue(errors.contains("Not a number: \"" + literal + "\""), errors);
        helper.succeed();
    }

    static void missingField(GameTestHelper helper) {
        var result = COUNT.parse(JsonOps.INSTANCE, JsonParser.parseString("{}"));
        String message = result.error().orElseThrow().message();
        helper.assertTrue(message.contains("$.count expected integer, got <missing>"), message);
        helper.succeed();
    }

    static void validInput(GameTestHelper helper) {
        var result = COUNT.parse(JsonOps.INSTANCE, JsonParser.parseString("{\"count\":7}"));
        helper.assertTrue(result.error().isEmpty() && result.result().orElseThrow() == 7, result.toString());
        helper.succeed();
    }
}
