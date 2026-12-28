package com.oficial.gemini.core.proxy

import org.junit.Assert.*
import org.junit.Test
import java.io.*

class LiveBridgeProtocolTest {
    @Test fun carriesTheLanguageOfTheWatch() {
        assertEquals("en", LiveBridgeProtocol.language(LiveBridgeProtocol.channel("en", "1234")))
        assertNull("un reloj anterior no lo manda", LiveBridgeProtocol.language(LiveBridgeProtocol.CHANNEL + "1234"))
        assertTrue(LiveBridgeProtocol.channel("es", "1234").startsWith(LiveBridgeProtocol.CHANNEL))
    }
    @Test fun preservesOrderedPcmAndEndMarker() {
        val buffer = ByteArrayOutputStream()
        val output = DataOutputStream(buffer)
        LiveBridgeProtocol.write(output, byteArrayOf(1, 2, 3, 4))
        LiveBridgeProtocol.write(output, ByteArray(0))
        val input = DataInputStream(ByteArrayInputStream(buffer.toByteArray()))
        assertArrayEquals(byteArrayOf(1, 2, 3, 4), LiveBridgeProtocol.read(input))
        assertEquals(0, LiveBridgeProtocol.read(input).size)
    }
    @Test(expected = IllegalArgumentException::class) fun rejectsOversizedAllocation() {
        val buffer = ByteArrayOutputStream()
        DataOutputStream(buffer).writeInt(Int.MAX_VALUE)
        LiveBridgeProtocol.read(DataInputStream(ByteArrayInputStream(buffer.toByteArray())))
    }
    @Test(expected = IllegalArgumentException::class) fun rejectsNegativeFrame() {
        val buffer = ByteArrayOutputStream()
        DataOutputStream(buffer).writeInt(-1)
        LiveBridgeProtocol.read(DataInputStream(ByteArrayInputStream(buffer.toByteArray())))
    }
}
