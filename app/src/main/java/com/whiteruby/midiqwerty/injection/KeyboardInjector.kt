package com.whiteruby.midiqwerty.injection

import com.whiteruby.midiqwerty.ipc.IKeyInjectorService

interface KeyboardInjector {
    fun injectKey(keyCode: Int, down: Boolean, metaState: Int, eventTime: Long, targetUid: Int): Boolean
    fun releaseAll(targetUid: Int)
    fun runUinputDiagnostics(): String
    fun isAlive(): Boolean = true
}

class ShizukuKeyboardInjector(private val remote: IKeyInjectorService) : KeyboardInjector {
    val processUid: Int get() = remote.processUid
    override fun injectKey(keyCode: Int, down: Boolean, metaState: Int, eventTime: Long, targetUid: Int) =
        remote.injectKey(keyCode, down, metaState, eventTime, targetUid)
    override fun releaseAll(targetUid: Int) = remote.releaseAll(targetUid)
    override fun runUinputDiagnostics(): String = remote.runUinputDiagnostics()
    override fun isAlive(): Boolean = remote.asBinder().isBinderAlive
}
