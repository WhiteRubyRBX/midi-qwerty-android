package com.whiteruby.midiqwerty.midi

import org.junit.Assert.assertEquals
import org.junit.Test

class MidiParserTest {
    @Test
    fun parsesMultipleMessagesWithRunningStatus() {
        val messages = mutableListOf<Triple<Int, Int, Int>>()
        val parser = MidiParser { status, data1, data2 ->
            messages += Triple(status, data1, data2)
        }

        val bytes = byteArrayOf(
            0x90.toByte(), 60, 100,
            61, 110,
            0x80.toByte(), 60, 0
        )
        parser.feed(bytes, 0, bytes.size)

        assertEquals(
            listOf(
                Triple(0x90, 60, 100),
                Triple(0x90, 61, 110),
                Triple(0x80, 60, 0)
            ),
            messages
        )
    }

    @Test
    fun ignoresRealtimeBytesWithoutResettingRunningStatus() {
        val messages = mutableListOf<Triple<Int, Int, Int>>()
        val parser = MidiParser { status, data1, data2 ->
            messages += Triple(status, data1, data2)
        }

        val bytes = byteArrayOf(
            0x90.toByte(), 64, 0xF8.toByte(), 90,
            65, 0xFE.toByte(), 100
        )
        parser.feed(bytes, 0, bytes.size)

        assertEquals(
            listOf(
                Triple(0x90, 64, 90),
                Triple(0x90, 65, 100)
            ),
            messages
        )
    }

    @Test
    fun respectsOffsetAndCount() {
        val messages = mutableListOf<Triple<Int, Int, Int>>()
        val parser = MidiParser { status, data1, data2 ->
            messages += Triple(status, data1, data2)
        }
        val bytes = byteArrayOf(
            0x90.toByte(), 1, 1,
            0x90.toByte(), 67, 127,
            0x90.toByte(), 2, 2
        )

        parser.feed(bytes, 3, 3)

        assertEquals(listOf(Triple(0x90, 67, 127)), messages)
    }
}
