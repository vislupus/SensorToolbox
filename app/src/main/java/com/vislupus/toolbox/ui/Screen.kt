package com.vislupus.toolbox.ui

import android.view.View
import com.vislupus.toolbox.MainActivity

/**
 * One full-screen destination. The host calls [onStart] when the screen becomes visible and
 * interactive and [onStop] when it stops being so; all sensors, audio and location work must
 * live strictly between the two so nothing keeps running in the background.
 */
abstract class Screen(protected val host: MainActivity) {
    abstract fun createView(): View

    open fun onStart() {}

    open fun onStop() {}

    /** Called after the system permission dialog returns, whatever the answer. */
    open fun onPermissionsResult() {}

    protected fun str(id: Int): String = host.getString(id)
}
