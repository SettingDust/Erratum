package settingdust.erratum;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.*;

import java.util.concurrent.atomic.AtomicReference;

public final class DiagnosticsTest {
    public static void main(String[] args) {
        JsonOps ops = JsonOps.INSTANCE;
        JsonElement root = JsonParser.parseString("{\"rules\":[{},{\"max.count\":\"bad\"}]}");
        MapLike<JsonElement> fields = ops.getMap(root).result().orElseThrow();
        JsonElement item = root.getAsJsonObject().getAsJsonArray("rules").get(1);
        MapLike<JsonElement> entry = ops.getMap(item).result().orElseThrow();
        DataResult<Integer> failure = Codec.INT.fieldOf("max.count").decode(ops, entry);
        DataResult<Integer> nested = Diagnostics.field(failure, "max.count", entry, Codec.INT);
        DataResult<Integer> list = Diagnostics.element(nested, 1, item, Codec.INT);
        DataResult<Integer> result = Diagnostics.source("file/demo.zip", "data/test/rules.json", Codec.INT, root,
            () -> Diagnostics.field(list, "rules", fields, Codec.INT.listOf()));
        require(error(result), "pack=file/demo.zip file=data/test/rules.json",
            "$.rules[1][\"max.count\"] expected integer, got \"bad\"", error(failure));

        DataResult<String> missing = Codec.STRING.fieldOf("id").decode(ops, entry);
        require(error(Diagnostics.field(missing, "id", entry, Codec.STRING)), "$.id expected string, got <missing>");
        DataResult<Integer> partial = DataResult.error(() -> "outside range", 42);
        DataResult<Integer> enriched = Diagnostics.element(partial, 0, -1, Codec.INT);
        require(error(enriched), "$[0]", "outside range");
        if (enriched.resultOrPartial(message -> {}).orElseThrow() != 42) throw new AssertionError("lost partial");
        if (Diagnostics.source("pack", "file", Codec.INT, 7, () -> Codec.INT.parse(ops, ops.createInt(7))).result().orElseThrow() != 7)
            throw new AssertionError("changed successful decode");

        JsonElement invalid = ops.createString("oops");
        require(error(Diagnostics.source("pack", "file", Codec.INT, invalid,
            () -> Codec.INT.parse(ops, invalid))), "$ expected integer, got " + invalid);

        // Some launchers load DFU before Mixin. Use only evidence from the original error.
        String raw = "Not a number: " + invalid;
        var unique = JsonParser.parseString("{\"max.count\":[\"oops\"]}");
        require(error(Diagnostics.source("pack", "file", null, unique, () -> DataResult.error(() -> raw))),
                "$[\"max.count\"][0] expected number, got \"oops\"", raw);
        var ambiguous = JsonParser.parseString("[\"oops\",\"oops\"]");
        require(error(Diagnostics.source("pack", "file", null, ambiguous, () -> DataResult.error(() -> raw))),
                "$ expected number, got " + ambiguous, raw);
        var missingKey = "No key count in MapLike[{}]";
        require(error(Diagnostics.source("pack", "file", null, JsonParser.parseString("[{}]"),
                () -> DataResult.error(() -> missingKey))), "$[0].count", "got <missing>", missingKey);
    }

    private static String error(DataResult<?> result) {
        AtomicReference<String> message = new AtomicReference<>();
        result.resultOrPartial(message::set);
        if (message.get() == null) throw new AssertionError("expected failure");
        return message.get();
    }

    private static void require(String actual, String... fragments) {
        for (String fragment : fragments) {
            if (!actual.contains(fragment)) throw new AssertionError(actual + " does not contain " + fragment);
        }
    }
}
