package dz.kherja.app.i18n

import dz.kherja.app.data.api.Capabilities
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CapabilitiesTest {
    private fun caps(j: String) = Capabilities(Json.parseToJsonElement(j).jsonObject)
    @Test fun missingEndpointMeansEverythingAvailableAndNoTesterShortcut() {
        val c = Capabilities()
        assertFalse(c.testerMode); assertTrue(c.isAvailable("bubu_ai")); assertTrue(c.isAvailable("anything"))
    }
    @Test fun testerModeAndNestedFeatures() {
        val c = caps("""{"tester_mode":true,"features":{"bubu_ai":false,"food":true}}""")
        assertTrue(c.testerMode); assertFalse(c.isAvailable("bubu_ai")); assertTrue(c.isAvailable("food")); assertTrue(c.isAvailable("parcels"))
    }
    @Test fun flatAndEnabledSuffixShapes() {
        val c = caps("""{"tester_mode":false,"bubu_ai_enabled":false,"mesh":false}""")
        assertFalse(c.testerMode); assertFalse(c.isAvailable("bubu_ai")); assertFalse(c.isAvailable("mesh"))
    }
}
