package com.dualphone.app

import com.dualphone.app.core.callerid.OpenDataDirectory
import com.dualphone.app.core.callerid.PrefixClassifier
import com.dualphone.app.core.common.CallerBadgeKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CallerIdEngineTest {
    @Test fun detectsFrenchTelemarketingAndTollFreeRanges() {
        val canvassing = PrefixClassifier.classify("+33162457890")
        assertEquals(CallerBadgeKind.SPAM, canvassing?.kind)
        assertEquals("TELEMARKETING", canvassing?.tag)

        val dom948 = PrefixClassifier.classify("0948123456")
        assertEquals(CallerBadgeKind.SPAM, dom948?.kind)

        val tollFreeFr = PrefixClassifier.classify("+33800123456")
        assertEquals(CallerBadgeKind.SPECIAL, tollFreeFr?.kind)
        assertEquals("TOLL_FREE", tollFreeFr?.tag)

        val tollFreeMa = PrefixClassifier.classify("+212800001234")
        assertEquals(CallerBadgeKind.SPECIAL, tollFreeMa?.kind)

        val regularMobile = PrefixClassifier.classify("+33612345678")
        assertNull(regularMobile)
    }

    @Test fun buildsFlexibleOverpassPhoneRegex() {
        val pattern = OpenDataDirectory.buildPhoneRegexPattern("+33 6 12 34 56 78")
        assertNotNull(pattern)
        val regex = Regex(pattern!!)
        assertTrue(regex.containsMatchIn("+33 6 12 34 56 78"))
        assertTrue(regex.containsMatchIn("06.12.34.56.78"))
        assertTrue(regex.containsMatchIn("06-12-34-56-78"))
    }

    @Test fun parsesOverpassAndWikidataPayloadsCleanly() {
        val osmJson = """
            {
              "version": 0.6,
              "elements": [
                {
                  "type": "node",
                  "id": 123,
                  "tags": {
                    "amenity": "pharmacy",
                    "name": "Pharmacie du Parc",
                    "phone": "+33 1 42 68 55 00"
                  }
                }
              ]
            }
        """.trimIndent()
        val hit = OpenDataDirectory.parseOverpassResponse(osmJson)
        assertEquals("Pharmacie du Parc", hit?.name)
        assertEquals("HEALTH", hit?.tag)
        assertEquals("OSM", hit?.source)

        assertNull(OpenDataDirectory.parseOverpassResponse("""{"elements":[]}"""))

        val wdJson = """
            {
              "results": {
                "bindings": [
                  { "itemLabel": { "type": "literal", "value": "Mairie de Lyon" } }
                ]
              }
            }
        """.trimIndent()
        val wdHit = OpenDataDirectory.parseWikidataResponse(wdJson)
        assertEquals("Mairie de Lyon", wdHit?.name)
        assertEquals("PUBLIC", wdHit?.tag)
        assertEquals("WIKIDATA", wdHit?.source)
    }
}
