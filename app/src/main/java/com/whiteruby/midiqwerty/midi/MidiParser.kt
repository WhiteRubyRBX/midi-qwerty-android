package com.whiteruby.midiqwerty.midi

class MidiParser(private val onMessage: (status: Int, data1: Int, data2: Int) -> Unit) {
    private var runningStatus = -1
    private var expectedData = 0
    private var firstData = -1
    private var received = 0

    fun feed(bytes: ByteArray, offset: Int, count: Int) {
        val end = (offset + count).coerceAtMost(bytes.size)
        for (index in offset until end) {
            val value = bytes[index].toInt() and 0xFF
            if (value >= 0xF8) continue
            if (value and 0x80 != 0) {
                if (value >= 0xF0) {
                    runningStatus = -1; expectedData = 0; received = 0
                    continue
                }
                runningStatus = value
                expectedData = when (value and 0xF0) {
                    0xC0, 0xD0 -> 1
                    0x80, 0x90, 0xA0, 0xB0, 0xE0 -> 2
                    else -> 0
                }
                received = 0; firstData = -1
                continue
            }
            if (runningStatus < 0 || expectedData == 0) continue
            if (received == 0) {
                firstData = value; received = 1
                if (expectedData == 1) {
                    onMessage(runningStatus, firstData, 0)
                    received = 0; firstData = -1
                }
            } else {
                onMessage(runningStatus, firstData, value)
                received = 0; firstData = -1
            }
        }
    }
}
