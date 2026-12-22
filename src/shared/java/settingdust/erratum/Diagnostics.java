package settingdust.erratum;

import com.google.gson.JsonPrimitive;
import com.mojang.serialization.*;
import org.slf4j.LoggerFactory;

import java.util.function.Supplier;

public final class Diagnostics {
    private static final String PATH = "[Erratum] $";

    private Diagnostics() {}

    public static <A> DataResult<A> source(String pack, String file, Decoder<?> decoder, Object input,
            Supplier<DataResult<A>> decode) {
        DataResult<A> result;
        try {
            result = decode.get();
        } catch (RuntimeException failure) {
            syntax(pack, file, failure);
            throw failure;
        }
        if (result.error().isEmpty()) return result;
        return result.mapError(message -> location(pack, file) + " | " + describe("", input, decoder, message));
    }

    public static void syntax(String pack, String file, Throwable error) {
        LoggerFactory.getLogger("Erratum").error("{} | {}", location(pack, file), error.getMessage());
    }

    private static String location(String pack, String file) {
        return "[Erratum] pack=" + pack + " file=" + file;
    }

    public static <A> DataResult<A> field(DataResult<A> result, String name, MapLike<?> fields, Decoder<?> decoder) {
        if (result.error().isEmpty()) return result;
        String key = name.matches("[A-Za-z_][A-Za-z_0-9]*") ? "." + name : "[" + new JsonPrimitive(name) + "]";
        return result.mapError(message -> describe(key, fields.get(name), decoder, message));
    }

    public static <A> DataResult<A> element(DataResult<A> result, int index, Object value, Decoder<?> decoder) {
        if (result.error().isEmpty()) return result;
        return result.mapError(message -> describe("[" + index + "]", value, decoder, message));
    }

    private static String describe(String segment, Object value, Decoder<?> decoder, String message) {
        // DFU joins independent failures before returning from the enclosing field.
        if (message.contains(PATH)) return message.replace(PATH, PATH + segment);
        String expected = expected(decoder, message);
        String actual = value == null ? "<missing>" : String.valueOf(value);
        if (actual.length() > 160) actual = actual.substring(0, 157) + "...";
        return PATH + segment + " expected " + expected + ", got " + actual + " | " + message;
    }

    private static String expected(Decoder<?> decoder, String message) {
        if (decoder == Codec.INT) return "integer";
        if (decoder == Codec.STRING) return "string";
        if (decoder == Codec.BOOL) return "boolean";
        if (decoder == Codec.LONG) return "long";
        if (decoder == Codec.FLOAT || decoder == Codec.DOUBLE) return "number";
        if (decoder == Codec.BYTE) return "byte";
        if (decoder == Codec.SHORT) return "short";
        if (decoder instanceof com.mojang.serialization.codecs.ListCodec<?>) return "list";
        if (message.startsWith("Not a number")) return "number";
        if (message.startsWith("Not a string")) return "string";
        if (message.startsWith("Not a boolean")) return "boolean";
        if (message.startsWith("Not a map") || message.startsWith("Not a JSON object")) return "object";
        if (message.startsWith("Not a list") || message.startsWith("Not a JSON array")) return "list";
        return "a valid value (see codec error)";
    }
}
