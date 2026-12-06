package app.foldertree

import android.annotation.SuppressLint
import android.app.Presentation
import android.content.Intent
import android.graphics.Color
import android.hardware.display.DisplayManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.Display
import android.view.KeyEvent
import android.view.ViewGroup
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.setViewTreeOnBackPressedDispatcherOwner
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import app.foldertree.ui.App
import app.foldertree.ui.LogTheme
import app.foldertree.ui.Part
import app.foldertree.ui.Splash
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val vm: LogViewModel by viewModels()
    private val displays by lazy { getSystemService(DisplayManager::class.java) }
    private var second: SecondScreen? = null
    private var started = false

    /** Android's own folder picker, for Android/data and Android/obb. */
    private val picker = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) vm.granted(vm.storage.keep(uri))
    }

    private val displayListener = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(id: Int) = updateSecondScreen()
        override fun onDisplayRemoved(id: Int) = updateSecondScreen()
        override fun onDisplayChanged(id: Int) = Unit
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        setContent {
            val s by vm.state.collectAsStateWithLifecycle()
            val part = if (!s.dual) Part.WHOLE else if (s.controlsOnSecond) Part.TREE else Part.CONTROLS
            LogTheme { App(s, vm, ::openAccessSetting, ::askForFolder, part); Splash(s.splash, s.firstLaunch, vm::endSplash) }
        }
        lifecycleScope.launch {
            // Posted, because the tap that changes this may come from the screen about to close.
            vm.state.map { it.useSecond }.distinctUntilChanged().collect { window.decorView.post { updateSecondScreen() } }
        }
    }

    override fun onStart() {
        super.onStart()
        started = true
        displays.registerDisplayListener(displayListener, null)
        updateSecondScreen()
    }

    override fun onResume() { super.onResume(); vm.refreshAccess() }

    override fun onStop() {
        started = false
        displays.unregisterDisplayListener(displayListener)
        second?.dismiss()
        second = null
        super.onStop()
    }

    private fun openAccessSetting() {
        val app = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:$packageName"))
        runCatching { startActivity(app) }.onFailure { runCatching { startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)) } }
    }

    private fun askForFolder(path: String) {
        runCatching { picker.launch(vm.storage.pickerStart(path)) }.onFailure { vm.notice("This device has no folder picker.") }
    }

    /** Opens or closes the other screen, as there is one and Options asks for it. */
    private fun updateSecondScreen() {
        if (!started) return
        val here = display?.displayId ?: Display.DEFAULT_DISPLAY
        val available = displays.displays.firstOrNull { it.displayId != here && it.state != Display.STATE_OFF }
        val other = available.takeIf { vm.state.value.useSecond }
        if (second?.display?.displayId != other?.displayId) {
            second?.dismiss()
            second = other?.let { runCatching { SecondScreen(it).apply { show() } }.getOrNull() }
        }
        vm.setDual(second != null, available != null)
    }

    /** The gamepad talks to whichever screen has focus, but always drives the controls. */
    @SuppressLint("RestrictedApi")
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val s = vm.state.value
        val screen = second
        return if (screen != null && s.dual && s.controlsOnSecond) screen.drive(event) else drive(event) { super.dispatchKeyEvent(it) }
    }

    /** A selects and B goes back on a gamepad. Y saves the log. */
    private fun drive(event: KeyEvent, pass: (KeyEvent) -> Boolean): Boolean {
        val down = event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0
        // Any button skips the logo, and does nothing else.
        if (vm.state.value.splash) { if (down) vm.endSplash(); return true }
        when (event.keyCode) {
            KeyEvent.KEYCODE_BUTTON_A -> return pass(KeyEvent(event.downTime, event.eventTime, event.action, KeyEvent.KEYCODE_DPAD_CENTER, event.repeatCount))
            KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_BACK -> if (down && !vm.back()) moveTaskToBack(true)
            KeyEvent.KEYCODE_BUTTON_Y -> if (down && vm.state.value.overlay == null) vm.export()
            KeyEvent.KEYCODE_BUTTON_X -> if (down && vm.state.value.dual) vm.swapScreens()
            else -> return pass(event)
        }
        return true
    }

    private inner class SecondScreen(display: Display) : Presentation(this, display) {
        override fun onCreate(savedInstanceState: Bundle?) {
            super.onCreate(savedInstanceState)
            setCancelable(false)
            val view = ComposeView(context).apply {
                setContent {
                    val s by vm.state.collectAsStateWithLifecycle()
                    LogTheme { App(s, vm, ::openAccessSetting, ::askForFolder, if (s.controlsOnSecond) Part.CONTROLS else Part.TREE); Splash(s.splash, s.firstLaunch, vm::endSplash) }
                }
            }
            window!!.decorView.let {
                it.setViewTreeLifecycleOwner(this@MainActivity)
                it.setViewTreeViewModelStoreOwner(this@MainActivity)
                it.setViewTreeSavedStateRegistryOwner(this@MainActivity)
                it.setViewTreeOnBackPressedDispatcherOwner(this@MainActivity)
            }
            setContentView(view)
            window!!.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT)
        }

        override fun dispatchKeyEvent(event: KeyEvent): Boolean =
            if (vm.state.value.controlsOnSecond) drive(event) else this@MainActivity.dispatchKeyEvent(event)

        fun drive(event: KeyEvent): Boolean {
            // Keys forwarded from the other screen don't end touch mode here by themselves.
            val content = (window!!.decorView.findViewById<ViewGroup>(android.R.id.content).getChildAt(0) as? ViewGroup)?.getChildAt(0)
            if (content?.isInTouchMode == true && event.keyCode in KeyEvent.KEYCODE_DPAD_UP..KeyEvent.KEYCODE_DPAD_CENTER) content.requestFocusFromTouch()
            return this@MainActivity.drive(event) { super.dispatchKeyEvent(it) }
        }
    }
}
