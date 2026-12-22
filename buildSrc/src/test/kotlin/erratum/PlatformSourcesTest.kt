package erratum

import org.junit.Assert.assertEquals
import org.junit.Test

class PlatformSourcesTest {
    private fun neo(line: String) = platformLine(line, "settingdust.erratum.neo", ".registry", "V1, V2")

    @Test fun relocatesOnlyDeclarations() {
        assertEquals("package settingdust.erratum.neo.mixin.registry;", neo("package settingdust.erratum.mixin;"))
        assertEquals("import settingdust.erratum.neo.Diagnostics;", neo("import settingdust.erratum.Diagnostics;"))
        for (line in listOf("// settingdust.erratum", "String text = \"settingdust.erratum\";", "@MixinExtras")) {
            assertEquals(line, neo(line))
        }
    }

    @Test fun scopesOnlyNeoMixins() {
        for (line in listOf("  @Mixin (Target.class)", "@Mixin", "@org.spongepowered.asm.mixin.Mixin(")) {
            assertEquals("@settingdust.erratum.neo.RequiresMinecraft({V1, V2}) $line", neo(line))
            assertEquals(line, platformLine(line, "settingdust.erratum.forge", "", ""))
        }
    }
}
