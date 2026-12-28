package com.oficial.gemini.core.proxy

import org.junit.Assert.*
import org.junit.Test
import java.io.*

class LiveBridgeProtocolTest {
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
