package settingdust.erratum.test;

import java.util.Map;

final class RegistryErrors {
    static final Map<String, String> CASES = Map.of(
            "nested", "$.items[1].count expected number, got \"bad\" | Not a number: \"bad\"",
            "missing", "$.items[0].count expected a valid value (see codec error), got <missing> | No key count in MapLike[{}]");

    private RegistryErrors() {}
}
