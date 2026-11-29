package com.laralnet.ext2drive.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TransferTelemetryTest {

    @Test
    fun `calculates speed and ETA accurately from byte samples`() {
        var now = 1_000L
        val calc = TransferTelemetryCalculator(clockMillis = { now })
        calc.reset(totalBytes = 100_000_000L) // 100 MB

        now = 3_000L // +2 seconds
        val snapshot = calc.update(uploadedBytes = 20_000_000L) // 20 MB uploaded -> 10 MB/s

        assertEquals(10_000_000L, snapshot.speedBytesPerSecond)
        assertEquals(8L, snapshot.estimatedRemainingSeconds) // 80 MB left / 10 MB/s = 8s
    }

    @Test
    fun `returns null ETA when speed is zero`() {
        var now = 1_000L
        val calc = TransferTelemetryCalculator(clockMillis = { now })
        calc.reset(totalBytes = 50_000_000L)
        now = 2_000L
        val snapshot = calc.update(uploadedBytes = 0L)
        assertEquals(0L, snapshot.speedBytesPerSecond)
        assertNull(snapshot.estimatedRemainingSeconds)
    }

    @Test
    fun `formats bytes and duration into readable strings`() {
        assertEquals("512 B", ByteFormatter.formatBytes(512L))
        assertEquals("1.5 MB", ByteFormatter.formatBytes((1.5 * 1024 * 1024).toLong()))
        assertEquals("2.00 GB", ByteFormatter.formatBytes(2L * 1024L * 1024L * 1024L))
        assertEquals("14.2 MB/s", ByteFormatter.formatSpeed((14.2 * 1024 * 1024).toLong()))
        assertEquals("01m 24s", ByteFormatter.formatDuration(84L))
        assertEquals("1h 02m", ByteFormatter.formatDuration(3720L))
    }
}
