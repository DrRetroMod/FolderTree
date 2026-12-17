package app.foldertree

import android.annotation.SuppressLint
import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.view.Display
import android.view.KeyEvent
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.foldertree.ui.App
import app.foldertree.ui.LogTheme
import app.foldertree.ui.Part
import app.foldertree.ui.Splash

/** The other screen of a device with two. MainActivity opens it, and both share one LogViewModel. */
class SecondActivity : ComponentActivity() {
    /** The display it opened on. */
    var at = Display.INVALID_DISPLAY
        private set
    var visible = false
        private set
    private var main: MainActivity? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        at = display?.displayId ?: Display.DEFAULT_DISPLAY
        // Without a main screen, Android brought back only this one. The main screen opens it again when it needs it.
        val main = MainActivity.now?.takeIf { it.secondOpened(this) }
        if (main == null) { finishAndRemoveTask(); return }
        this.main = main
        val vm = main.vm
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        setContent {
            val s by vm.state.collectAsStateWithLifecycle()
            LogTheme {
                App(s, vm, main::openAccessSetting, main::askForFolder, if (s.controlsOnSecond) Part.CONTROLS else Part.TREE)
                Splash(s.splash, s.firstLaunch, vm::endSplash)
            }
        }
    }

    override fun onStart() { super.onStart(); visible = true; main?.secondChanged(this) }

    override fun onStop() { visible = false; main?.secondChanged(this); super.onStop() }

    override fun onDestroy() { if (isFinishing) main?.secondClosed(this); super.onDestroy() }

    @SuppressLint("RestrictedApi")
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val main = main ?: return super.dispatchKeyEvent(event)
        return if (main.vm.state.value.controlsOnSecond) main.drive(event) { super.dispatchKeyEvent(it) } else main.forwarded(event)
    }

    /** A key pressed on the main screen. */
    @SuppressLint("RestrictedApi")
    fun forwarded(event: KeyEvent): Boolean {
        leaveTouchMode(event)
        return main?.drive(event) { super.dispatchKeyEvent(it) } ?: false
    }
}

/** Keys forwarded from the other screen don't end touch mode by themselves. */
fun Activity.leaveTouchMode(event: KeyEvent) {
    val content = (findViewById<ViewGroup>(android.R.id.content).getChildAt(0) as? ViewGroup)?.getChildAt(0)
    if (content?.isInTouchMode == true && event.keyCode in KeyEvent.KEYCODE_DPAD_UP..KeyEvent.KEYCODE_DPAD_CENTER) content.requestFocusFromTouch()
}
