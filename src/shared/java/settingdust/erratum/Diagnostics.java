package settingdust.erratum;

import com.google.gson.JsonPrimitive;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.mojang.serialization.*;
import org.slf4j.LoggerFactory;

import java.util.function.Supplier;

public final class Diagnostics {
    private static final String PATH = "[Erratum] $";
    // DFU may evaluate mapError long after decode returns. Capture the path before unwinding.
    private static final ThreadLocal<Frame> CURRENT = new ThreadLocal<>();

    private static final class Frame {
        final Frame parent;
        final String field;
        final int index;
        boolean childFailed;

        Frame(Frame parent, String field, int index) {
            this.parent = parent;
            this.field = field;
            this.index = index;
        }

        <A> DataResult<A> run(Supplier<DataResult<A>> decode) {
            Frame previous = CURRENT.get();
            CURRENT.set(this);
            try {
                var result = decode.get();
                if (parent != null && result.error().isPresent()) parent.childFailed = true;
                return result;
            } finally {
                if (previous == null) CURRENT.remove();
                else CURRENT.set(previous);
            }
        }

        String path() {
            var path = new StringBuilder();
            appendTo(path);
            return path.toString();
        }

        void appendTo(StringBuilder path) {
            if (parent != null) parent.appendTo(path);
            if (field != null) path.append(fieldKey(field));
            else if (index >= 0) path.append('[').append(index).append(']');
        }
    }

    private Diagnostics() {}

    public static <A> DataResult<A> source(String pack, String file, Decoder<?> decoder, Object input,
            Supplier<DataResult<A>> decode) {
        DataResult<A> result;
        var root = new Frame(null, null, -1);
        try {
            result = root.run(decode);
        } catch (RuntimeException failure) {
            syntax(pack, file, failure);
            throw failure;
        }
        if (result.error().isEmpty()) return result;
        return result.mapError(message -> location(pack, file) + " | " +
                (root.childFailed && message.contains(PATH) ? message : describeSource(input, decoder, message)));
    }

    // Forge can load DFU outside the Mixin transformer. Only use unambiguous JSON evidence.
    private static String describeSource(Object input, Decoder<?> decoder, String message) {
        if (input instanceof JsonElement json && (message.startsWith("No key ")
                || message.startsWith("Not a number: ") || message.startsWith("Not a string: ")
                || message.startsWith("Not a boolean: "))) {
            var match = new JsonFailure(message);
            if (match.find(json, "", 0) && match.path != null && !match.path.isEmpty()) {
                return describe(match.path, match.value, null, message);
            }
        }
        return describe("", input, decoder, message);
    }

    private static final class JsonFailure {
        private final String error;
        private String path;
        private JsonElement value;

        JsonFailure(String error) {
            this.error = error;
        }

        boolean find(JsonElement node, String current, int depth) {
            if (depth > 64) return false;
            if (node.isJsonObject()) {
                var object = node.getAsJsonObject();
                int split = error.indexOf(" in MapLike[");
                if (error.startsWith("No key ") && split > 7) {
                    String key = error.substring(7, split);
                    JsonElement value = object.get(key);
                    if ((value == null || value.isJsonNull()) && error.substring(split + 12).equals(object + "]")
                            && !record(current + fieldKey(key), value)) return false;
                }
                for (var entry : object.entrySet()) {
                    if (!find(entry.getValue(), current + fieldKey(entry.getKey()), depth + 1)) return false;
                }
            } else if (node.isJsonArray()) {
                int i = 0;
                for (var item : node.getAsJsonArray()) {
                    if (!find(item, current + "[" + i++ + "]", depth + 1)) return false;
                }
            } else {
                String actual = node.toString();
                if (error.equals("Not a number: " + actual) || error.equals("Not a string: " + actual)
                        || error.equals("Not a boolean: " + actual)) return record(current, node);
            }
            return true;
        }

        private boolean record(String candidate, JsonElement actual) {
            if (path != null) return false;
            path = candidate;
            value = actual;
            return true;
        }
    }

    public static void syntax(String pack, String file, Throwable error) {
        LoggerFactory.getLogger("Erratum").error("{} | {}", location(pack, file), error.getMessage());
    }

    private static String location(String pack, String file) {
        return "[Erratum] pack=" + pack + " file=" + file;
    }

    public static <A> DataResult<A> field(String name, MapLike<?> fields, Decoder<?> decoder,
            Supplier<DataResult<A>> decode) {
        var frame = new Frame(CURRENT.get(), name, -1);
        return at(frame, decoder, () -> fieldValue(fields, name), decode);
    }

    private static Object fieldValue(MapLike<?> fields, String name) {
        Object value = fields.get(name);
        if (value != null) return value;
        // JsonOps.getMap collapses JsonNull to Java null, but entries still contains the key.
        var key = new JsonPrimitive(name);
        return fields.entries().anyMatch(entry -> key.equals(entry.getFirst())) ? JsonNull.INSTANCE : null;
    }

    private static String fieldKey(String name) {
        return name.matches("[A-Za-z_][A-Za-z_0-9]*") ? "." + name : "[" + new JsonPrimitive(name) + "]";
    }

    public static <A> DataResult<A> element(int index, Object value, Decoder<?> decoder,
            Supplier<DataResult<A>> decode) {
        var frame = new Frame(CURRENT.get(), null, index);
        return at(frame, decoder, () -> value == null ? JsonNull.INSTANCE : value, decode);
    }

    private static <A> DataResult<A> at(Frame frame, Decoder<?> decoder, Supplier<Object> value,
            Supplier<DataResult<A>> decode) {
        var result = frame.run(decode);
        if (result.error().isEmpty()) return result;
        String path = frame.path();
        boolean nested = frame.childFailed;
        return result.mapError(message -> nested && message.contains(PATH + path) ? message
                : describe(path, value.get(), decoder, message));
    }

    private static String describe(String segment, Object value, Decoder<?> decoder, String message) {
        if (value instanceof JsonElement json && json.isJsonArray()
                && decoder instanceof com.mojang.serialization.codecs.ListCodec<?>) {
            return PATH + segment + " | " + message;
        }
        String actual = value == null ? "<missing>" : String.valueOf(value);
        String expected = expected(decoder, actual, message);
        if (actual.length() > 160) actual = actual.substring(0, 157) + "...";
        return PATH + segment + " expected " + expected + ", got " + actual + " | " + message;
    }

    private static String expected(Decoder<?> decoder, String actual, String message) {
        if (decoder == Codec.INT) return "integer";
        if (decoder == Codec.STRING) return "string";
        if (decoder == Codec.BOOL) return "boolean";
        if (decoder == Codec.LONG) return "long";
        if (decoder == Codec.FLOAT || decoder == Codec.DOUBLE) return "number";
        if (decoder == Codec.BYTE) return "byte";
        if (decoder == Codec.SHORT) return "short";
        if (decoder instanceof com.mojang.serialization.codecs.ListCodec<?>) return "list";
        // A child error can be propagated verbatim or joined with other errors.
        int split = message.indexOf(": ");
        if (split >= 0 && message.substring(split + 2).equals(actual)) {
            switch (message.substring(0, split)) {
                case "Not a number": return "number";
                case "Not a string": return "string";
                case "Not a boolean": return "boolean";
                case "Not a map", "Not a JSON object": return "object";
                case "Not a list", "Not a JSON array": return "list";
            }
        }
        return "a valid value (see codec error)";
    }
}
