package pro.opencode.mobile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import pro.opencode.mobile.net.peekSseEventType

class BackgroundPolicyTest {
    @Test
    fun peeksEventTypeWithoutParsingJson() {
        assertEquals(
            "session.reasoning.delta",
            peekSseEventType("""{"id":"evt_1","created":1,"type":"session.reasoning.delta","data":{"delta":"x"}}"""),
        )
        assertEquals("server.connected", peekSseEventType("""{"type": "server.connected", "data":{}}"""))
        assertNull(peekSseEventType("""{"id":"evt_1","data":{}}"""))
        assertNull(peekSseEventType("not json"))
    }
}
