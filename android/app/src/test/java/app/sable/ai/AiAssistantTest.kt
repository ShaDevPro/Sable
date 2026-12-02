package app.sable.ai

import org.junit.Assert.assertEquals
import org.junit.Test

class AiAssistantTest {
    @Test
    fun excludesNvidiaModelsWithoutChatEndpoints() {
        val assistant = AiAssistant()

        assertEquals(true, assistant.isNonChatModel("bigcode/starcoder2-15b"))
        assertEquals(true, assistant.isNonChatModel("fastino/gliner2-pii"))
        assertEquals(false, assistant.isNonChatModel("nvidia/nemotron-3.5-super-vl-120b-a12b"))
        assertEquals(false, assistant.isNonChatModel("nvidia/nemotron-3-ultra-550b-a55b"))
    }

    @Test
    fun providerErrorIncludesDetail() {
        assertEquals(
            "Provider request failed (HTTP 404): Unknown model.",
            formatProviderError(404, "Unknown model."),
        )
    }

    @Test
    fun providerErrorFallsBackWhenDetailIsMissing() {
        assertEquals(
            "Provider request failed (HTTP 404).",
            formatProviderError(404, null),
        )
    }
}
