package com.whiteruby.midiqwerty.midi

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ModifierManagerTest {
    @Test
    fun keepsModifierDownUntilEveryNoteReleasesIt() {
        val events = mutableListOf<Pair<Int, Boolean>>()
        val manager = ModifierManager { code, down ->
            events += code to down
            true
        }

        assertTrue(manager.acquire(113))
        assertTrue(manager.acquire(113))
        assertTrue(manager.release(113))
        assertEquals(listOf(113 to true), events)

        assertTrue(manager.release(113))
        assertEquals(listOf(113 to true, 113 to false), events)
    }

    @Test
    fun failedModifierDownDoesNotCreateAReference() {
        var acceptDown = false
        val events = mutableListOf<Pair<Int, Boolean>>()
        val manager = ModifierManager { code, down ->
            events += code to down
            !down || acceptDown
        }

        assertFalse(manager.acquire(113))
        acceptDown = true
        assertTrue(manager.acquire(113))
        assertTrue(manager.release(113))

        assertEquals(
            listOf(113 to true, 113 to true, 113 to false),
            events
        )
    }

    @Test
    fun releaseAllReleasesEveryActiveModifier() {
        val events = mutableListOf<Pair<Int, Boolean>>()
        val manager = ModifierManager { code, down ->
            events += code to down
            true
        }

        assertTrue(manager.acquire(113))
        assertTrue(manager.acquire(59))
        manager.releaseAll()

        assertEquals(
            listOf(113 to true, 59 to true, 113 to false, 59 to false),
            events
        )
    }
}
