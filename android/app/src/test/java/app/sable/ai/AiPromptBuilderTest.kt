package app.sable.ai

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AiPromptBuilderTest {
    @Test
    fun promptOmitsSensitiveMessagesAndDraftAndLimitsHistory() {
        val history = (1..6).map { index ->
            AiContextMessage(
                role = "Contact",
                text = if (index == 5) "Your verification code is 123456" else "Message $index",
                sensitive = index == 5,
            )
        }

        val prompt = AiPromptBuilder.build(
            action = AiWritingAction.REPLY,
            draft = "My verification code is 987654",
            history = history,
            language = "English",
            draftSensitive = true,
        )

        assertTrue(prompt.user.contains("Message 6"))
        assertFalse(prompt.user.contains("Message 1"))
        assertTrue(prompt.user.contains("[verification-code message omitted]"))
        assertFalse(prompt.user.contains("123456"))
        assertFalse(prompt.user.contains("987654"))
    }
}
