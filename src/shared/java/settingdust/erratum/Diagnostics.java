package settingdust.erratum;

import com.google.gson.JsonPrimitive;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.mojang.serialization.*;
import org.slf4j.LoggerFactory;

import java.util.Arrays;
import java.util.function.Supplier;

public final class Diagnostics {
    private static final String PATH = "[Erratum] $";
    private static final ThreadLocal<DecodePath> CURRENT = ThreadLocal.withInitial(DecodePath::new);

    public static Object[] logArguments(String pack, String file, Object[] args) {
        Object[] values = new Object[args.length + 1];
        values[0] = location(pack, file);
        System.arraycopy(args, 0, values, 1, args.length);
        return values;
    }

    // Reuse slots across siblings. Only a failed decode needs a path that outlives the stack.
    private static final class DecodePath {
        private String[] fields = new String[8];
        private int[] indices = new int[8];
        private int depth;
        private int root;

        void push(String field, int index) {
            if (depth == fields.length) {
                fields = Arrays.copyOf(fields, depth * 2);
                indices = Arrays.copyOf(indices, depth * 2);
            }
            fields[depth] = field;
            indices[depth++] = index;
        }

        void pop() {
            fields[--depth] = null;
        }

        String snapshot() {
            var path = new StringBuilder();
            for (int i = root; i < depth; i++) {
                if (fields[i] != null) path.append(fieldKey(fields[i]));
                else if (indices[i] >= 0) path.append('[').append(indices[i]).append(']');
            }
            return path.toString();
        }
    }

    private Diagnostics() {}

    public static <A> DataResult<A> source(String pack, String file, Decoder<?> decoder, Object input,
            Supplier<DataResult<A>> decode) {
        DataResult<A> result;
        var path = CURRENT.get();
        int previousRoot = path.root;
        path.root = path.depth;
        try {
            result = decode.get();
        } catch (RuntimeException failure) {
            syntax(pack, file, failure);
            throw failure;
        } finally {
            path.root = previousRoot;
        }
        if (result.error().isEmpty()) return result;
        String prefix = location(pack, file) + " | ";
        if (input instanceof JsonElement json) {
            return result.mapError(message -> prefix + (message.startsWith(PATH)
                    ? message : describeSource(json, decoder, message)));
        }
        return annotate(result, prefix, "", decoder, () -> input);
    }

    // Forge can load DFU outside the Mixin transformer. Only use unambiguous JSON evidence.
    private static String describeSource(JsonElement json, Decoder<?> decoder, String message) {
        if (message.startsWith("No key ") || errorType(message) != null) {
            var match = new JsonFailure(message);
            if (match.find(json, "", 0) && match.path != null && !match.path.isEmpty()) {
                return describe(match.path, render(match.value, null), null, message);
            }
        }
        return describe("", render(json, decoder), decoder, message);
    }

    private static final class JsonFailure {
        private final String error;
        private final String actual;
        private String path;
        private JsonElement value;

        JsonFailure(String error) {
            this.error = error;
            actual = error.startsWith("No key ") ? null : error.substring(error.indexOf(": ") + 2);
        }

        boolean find(JsonElement node, String current, int depth) {
            if (depth > 64) return false;
            // Check the shape first so a scalar failure never serializes whole subtrees.
            if (actual != null && node.isJsonObject() == actual.startsWith("{")
                    && node.isJsonArray() == actual.startsWith("[") && actual.equals(node.toString())) {
                return record(current, node);
            }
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
        return at(name, -1, fields, null, decoder, decode);
    }

    // Only JsonOps maps guarantee JSON keys and support checking for explicit nulls.
    private static final Class<?> JSON_MAP = JsonOps.INSTANCE.getMap(new com.google.gson.JsonObject())
            .result().orElseThrow().getClass();

    private static Object fieldValue(MapLike<?> fields, String name) {
        Object value = fields.get(name);
        if (value != null || !JSON_MAP.isInstance(fields)) return value;
        // JsonOps.getMap collapses JsonNull to Java null, but entries still contains the key.
        var key = new JsonPrimitive(name);
        return fields.entries().anyMatch(entry -> key.equals(entry.getFirst())) ? JsonNull.INSTANCE : null;
    }

    private static String fieldKey(String name) {
        return name.matches("[A-Za-z_][A-Za-z_0-9]*") ? "." + name : "[" + new JsonPrimitive(name) + "]";
    }

    public static <A> DataResult<A> element(int index, Object value, Decoder<?> decoder,
            Supplier<DataResult<A>> decode) {
        return at(null, index, null, value, decoder, decode);
    }

    private static <A> DataResult<A> at(String name, int index, MapLike<?> fields, Object value,
            Decoder<?> decoder, Supplier<DataResult<A>> decode) {
        var path = CURRENT.get();
        path.push(name, index);
        DataResult<A> result;
        String snapshot;
        try {
            result = decode.get();
            if (result.error().isEmpty()) return result;
            snapshot = path.snapshot();
        } finally {
            path.pop();
        }
        return annotate(result, "", snapshot, decoder, fields != null
                ? () -> fieldValue(fields, name)
                : () -> value == null ? JsonNull.INSTANCE : value);
    }

    private static <A> DataResult<A> annotate(DataResult<A> result, String prefix, String path,
            Decoder<?> decoder, Supplier<Object> value) {
        String actual;
        try {
            actual = render(value.get(), decoder);
        } catch (RuntimeException unavailable) {
            // Third-party maps and values may not support diagnostic reads or rendering.
            return result.mapError(message -> prefix + PATH + path + " | " + message);
        }
        return result.mapError(message -> prefix + (path.isEmpty() || !message.contains(PATH + path)
                ? describe(path, actual, decoder, message) : message));
    }

    private static String render(Object value, Decoder<?> decoder) {
        // The container is already a list. Its element failure may be ambiguous.
        if (value instanceof JsonElement json && json.isJsonArray()
                && decoder instanceof com.mojang.serialization.codecs.ListCodec<?>) return null;
        return value == null ? "<missing>" : String.valueOf(value);
    }

    private static String describe(String segment, String actual, Decoder<?> decoder, String message) {
        if (actual == null) return PATH + segment + " | " + message;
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
            String type = errorType(message);
            if (type != null) return type;
        }
        return "a valid value (see codec error)";
    }

    private static String errorType(String message) {
        int split = message.indexOf(": ");
        if (split < 0) return null;
        return switch (message.substring(0, split)) {
            case "Not a number" -> "number";
            case "Not a string" -> "string";
            case "Not a boolean" -> "boolean";
            case "Not a map", "Not a JSON object", "Not a json object" -> "object";
            case "Not a list", "Not a JSON array", "Not a json array" -> "list";
            default -> null;
        };
    }
}
