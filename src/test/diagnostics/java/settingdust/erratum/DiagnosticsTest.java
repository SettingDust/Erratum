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
        DataResult<Integer> result = Diagnostics.source("file/demo.zip", "data/test/rules.json", Codec.INT, root,
                () -> Diagnostics.field("rules", fields, Codec.INT.listOf(),
                        () -> Diagnostics.element(1, item, Codec.INT,
                                () -> Diagnostics.field("max.count", entry, Codec.INT, () -> failure))));
        require(error(result), "pack=file/demo.zip file=data/test/rules.json",
            "$.rules[1][\"max.count\"] expected integer, got \"bad\"", error(failure));

        DataResult<String> missing = Codec.STRING.fieldOf("id").decode(ops, entry);
        require(error(Diagnostics.field("id", entry, Codec.STRING, () -> missing)), "$.id expected string, got <missing>");
        DataResult<Integer> partial = DataResult.error(() -> "outside range", 42);
        DataResult<Integer> enriched = Diagnostics.element(0, -1, Codec.INT, () -> partial);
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
        var ambiguous = JsonParser.parseString("{\"a\":\"oops\",\"b\":\"oops\"}");
        for (String cause : new String[] {raw, raw + "; Not a number: 7"}) {
            String diagnostic = error(Diagnostics.source("pack", "file", null, ambiguous, () -> DataResult.error(() -> cause)));
            require(diagnostic, "pack=pack file=file", cause);
            if (diagnostic.contains("expected number")) throw new AssertionError(diagnostic);
        }
        var missingKey = "No key count in MapLike[{}]";
        require(error(Diagnostics.source("pack", "file", null, JsonParser.parseString("[{}]"),
                () -> DataResult.error(() -> missingKey))), "$[0].count", "got <missing>", missingKey);

        var explicit = JsonParser.parseString("{\"count\":null}");
        var values = ops.getMap(explicit).result().orElseThrow();
        var nullFailure = Codec.INT.fieldOf("count").decode(ops, values);
        require(error(Diagnostics.field("count", values, Codec.INT, () -> nullFailure)),
                "$.count expected integer, got null", error(nullFailure));
        require(error(Diagnostics.source("pack", "file", null, explicit, () -> nullFailure)),
                "$.count", "got null", error(nullFailure));

        var marker = ops.createString("[Erratum] $.literal");
        String original = "[Erratum] $.original; [Erratum] $";
        var combined = Diagnostics.field("rules", fields, Codec.INT.listOf(), () -> {
            var first = Diagnostics.element(0, marker, Codec.INT, () -> Codec.INT.parse(ops, marker));
            var second = Diagnostics.element(1, 7, Codec.INT, () -> DataResult.error(() -> original, 42));
            return first.apply2stable(Integer::sum, second);
        });
        require(error(combined),
                "$.rules[0] expected integer, got " + marker, "Not a number: " + marker,
                "$.rules[1] expected integer, got 7", original);
        require(error(Diagnostics.source("pack", "file", Codec.INT, marker, () -> Codec.INT.parse(ops, marker))),
                "$ expected integer, got " + marker, "Not a number: " + marker);

        var listNull = JsonParser.parseString("[null]");
        ops.getList(listNull).result().orElseThrow().accept(value -> {
            var decoded = Diagnostics.element(0, value, Codec.INT, () -> Codec.INT.parse(ops, value));
            require(error(decoded), "$[0] expected integer, got null");
        });
        var fake = ops.createString("text; [Erratum] $.fake expected number, got X | tail");
        var bad = Codec.INT.parse(ops, fake);
        require(error(Diagnostics.element(2, fake, Codec.INT, () -> bad)), "$[2] expected integer", error(bad));
        var wrapped = Diagnostics.field("rules", fields, Codec.INT.listOf(), () ->
                Diagnostics.element(0, invalid, Codec.INT, () -> Codec.INT.parse(ops, invalid))
                        .mapError(reason -> "validation failed: " + reason));
        require(error(wrapped),
                "validation failed: [Erratum] $.rules[0] expected integer");
        var duplicates = JsonParser.parseString("[1,1]");
        var strings = Codec.STRING.listOf();
        var aggregate = error(Diagnostics.source("pack", "file", strings, duplicates, () -> strings.parse(ops, duplicates)));
        require(aggregate, "pack=pack file=file", error(strings.parse(ops, duplicates)));
        if (aggregate.contains("expected list")) throw new AssertionError(aggregate);

        var thrown = new IllegalStateException("decode failed");
        try {
            Diagnostics.field("rules", fields, Codec.INT, () -> { throw thrown; });
            throw new AssertionError("swallowed exception");
        } catch (IllegalStateException caught) {
            if (caught != thrown) throw caught;
        }
        require(error(Diagnostics.element(3, fake, Codec.INT, () -> bad)), "$[3] expected integer");

        String key = "设定\"\\项";
        var escaped = new com.google.gson.JsonObject();
        escaped.add(key, invalid);
        var map = ops.getMap(escaped).result().orElseThrow();
        var deep = Diagnostics.element(1, escaped, null, () -> Diagnostics.element(2, escaped, null,
                () -> Diagnostics.field(key, map, Codec.INT, () -> Codec.INT.parse(ops, invalid))));
        require(error(deep), "$[1][2][\"设定\\\"\\\\项\"] expected integer", raw);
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
