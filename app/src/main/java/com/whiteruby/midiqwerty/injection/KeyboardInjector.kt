package com.whiteruby.midiqwerty.injection

import com.whiteruby.midiqwerty.ipc.IKeyInjectorService

/**
 * Boundary between MIDI note processing and the mechanism used to inject Android keys.
 */
interface KeyboardInjector {
    fun injectKey(keyCode: Int, down: Boolean, metaState: Int, eventTime: Long): Boolean
    fun releaseAll()
    fun isAlive(): Boolean = true
}

class ShizukuKeyboardInjector(
    private val remote: IKeyInjectorService
) : KeyboardInjector {
    val processUid: Int
        get() = remote.processUid

    override fun injectKey(
        keyCode: Int,
        down: Boolean,
        metaState: Int,
        eventTime: Long
    ): Boolean = remote.injectKey(keyCode, down, metaState, eventTime)

    override fun releaseAll() = remote.releaseAll()
    override fun isAlive(): Boolean = remote.asBinder().isBinderAlive
}
