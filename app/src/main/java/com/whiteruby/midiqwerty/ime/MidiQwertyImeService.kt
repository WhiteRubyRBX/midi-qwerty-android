package com.whiteruby.midiqwerty.ime

import android.inputmethodservice.InputMethodService
import android.view.View
import android.view.Gravity
import android.view.inputmethod.EditorInfo
import android.widget.TextView
import com.whiteruby.midiqwerty.injection.ImeInputBridge

class MidiQwertyImeService : InputMethodService() {
    override fun onCreateInputView(): View {
        return TextView(this).apply {
            text = "MIDI → QWERTY ativo"
            textSize = 14f
            gravity = Gravity.CENTER
            setPadding(20, 12, 20, 12)
            minHeight = (48 * resources.displayMetrics.density).toInt()
            setBackgroundColor(0xFFF1F4F4.toInt())
            setTextColor(0xFF263238.toInt())
        }
    }

    override fun onStartInput(info: EditorInfo?, restarting: Boolean) {
        super.onStartInput(info, restarting)
        ImeInputBridge.attach(currentInputConnection)
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        ImeInputBridge.attach(currentInputConnection)
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        ImeInputBridge.releaseAll()
        ImeInputBridge.attach(null)
        super.onFinishInputView(finishingInput)
    }

    override fun onFinishInput() {
        ImeInputBridge.releaseAll()
        ImeInputBridge.attach(null)
        super.onFinishInput()
    }

    override fun onDestroy() {
        ImeInputBridge.releaseAll()
        ImeInputBridge.attach(null)
        super.onDestroy()
    }
}
