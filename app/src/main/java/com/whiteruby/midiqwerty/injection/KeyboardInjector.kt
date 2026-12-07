package com.whiteruby.midiqwerty.injection

import com.whiteruby.midiqwerty.ipc.IKeyInjectorService

/** Shizuku-backed output of resolved characters, without modifier key presses. */
interface KeyboardInjector {
    fun injectCharacter(character: String, eventTime: Long): Boolean
    fun releaseAll()
    fun isAlive(): Boolean = true
}

class ShizukuKeyboardInjector(
    private val remote: IKeyInjectorService
) : KeyboardInjector {
    val processUid: Int
        get() = remote.processUid

    override fun injectCharacter(character: String, eventTime: Long): Boolean =
        remote.injectCharacter(character, eventTime)

    override fun releaseAll() = remote.releaseAll()
    override fun isAlive(): Boolean = remote.asBinder().isBinderAlive
}
