package app.foldertree

import android.annotation.SuppressLint
import android.app.ActivityOptions
import android.content.Intent
import android.graphics.Color
import android.hardware.display.DisplayManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.Display
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import app.foldertree.ui.App
import app.foldertree.ui.LogTheme
import app.foldertree.ui.Part
import app.foldertree.ui.Splash
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    val vm: LogViewModel by viewModels()
    private val displays by lazy { getSystemService(DisplayManager::class.java) }
    /** The bottom screen's activity, from when it opens until it closes. */
    private var second: SecondActivity? = null
    private var available: Display? = null
    private var started = false

    /** Android's own folder picker, for Android/data and Android/obb. */
    private val picker = registerForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) vm.granted(vm.storage.keep(uri))
    }

    private val displayListener = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(id: Int) = updateSecondScreen()
        override fun onDisplayRemoved(id: Int) {
            // Android would move the other screen's window over this one.
            if (second?.at == id) closeSecond()
            updateSecondScreen()
        }
        // Also sent for small things like rotation, so only act when the screen turns on or off.
        override fun onDisplayChanged(id: Int) { if (findOther()?.displayId != available?.displayId) updateSecondScreen() }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        now = this
        displays.registerDisplayListener(displayListener, null)
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        setContent {
            val s by vm.state.collectAsStateWithLifecycle()
            val part = if (!s.dual) Part.WHOLE else if (s.controlsOnSecond) Part.TREE else Part.CONTROLS
            LogTheme { App(s, vm, ::openAccessSetting, ::askForFolder, part); Splash(s.splash, s.firstLaunch, vm::endSplash) }
        }
        lifecycleScope.launch {
            // Posted, because the tap that changes this may come from the screen about to close.
            vm.state.map { it.useSecond to it.secondAsks }.distinctUntilChanged().collect { window.decorView.post { updateSecondScreen() } }
        }
    }

    override fun onStart() {
        super.onStart()
        started = true
        updateSecondScreen()
    }

    override fun onResume() { super.onResume(); vm.refreshAccess(); Updates.opened(this) }

    /** The other screen stays open, so it can still be used while this one shows something else. */
    override fun onStop() { started = false; super.onStop() }

    override fun onDestroy() {
        displays.unregisterDisplayListener(displayListener)
        closeSecond()
        if (now === this) now = null
        super.onDestroy()
    }

    fun openAccessSetting() {
        val app = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:$packageName"))
        runCatching { startActivity(app) }.onFailure { runCatching { startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)) } }
    }

    /** Lets the new version open itself after an update. */
    fun openRestartSetting() {
        runCatching { startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))) }
    }

    fun askForFolder(path: String) {
        runCatching { picker.launch(vm.storage.pickerStart(path)) }.onFailure { vm.notice("This device has no folder picker.") }
    }

    private fun here() = display?.displayId ?: Display.DEFAULT_DISPLAY

    /** The screen this app isn't on, or null. Screens made for showing apps come first. */
    private fun findOther(): Display? = (displays.getDisplays(DisplayManager.DISPLAY_CATEGORY_PRESENTATION) + displays.displays)
        .firstOrNull { it.displayId != here() && it.flags and Display.FLAG_PRIVATE == 0 && it.state != Display.STATE_OFF }

    /** Opens or closes the other screen, as there is one and Options asks for it. */
    private fun updateSecondScreen() {
        available = findOther()
        val other = available.takeIf { vm.state.value.useSecond }
        if (other == null) closeSecond()
        else if (started && second.let { it == null || !it.visible || it.at != other.displayId }) openSecond(other)
        showDual()
    }

    private fun openSecond(on: Display) {
        val intent = Intent(this, SecondActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { startActivity(intent, ActivityOptions.makeBasic().setLaunchDisplayId(on.displayId).toBundle()) }.onFailure { refused() }
    }

    private fun closeSecond() { val open = second; second = null; open?.finishAndRemoveTask(); showDual() }

    private fun refused() { vm.setUseSecond(false); vm.notice("This device doesn't let apps use its second screen.") }

    /** This screen shows everything until the other one is really there. */
    private fun showDual() = vm.setDual(second?.visible == true, available != null)

    /** The other screen has opened. False if it has nothing to do there. */
    fun secondOpened(screen: SecondActivity): Boolean {
        if (!vm.state.value.useSecond) return false
        if (screen.at == here()) { refused(); return false }
        second = screen
        return true
    }

    fun secondChanged(screen: SecondActivity) { if (second === screen) showDual() }

    /** Closed by hand rather than from here, so it stays closed until Options asks for it again. */
    fun secondClosed(screen: SecondActivity) { if (second === screen) { second = null; vm.setUseSecond(false); showDual() } }

    /** The gamepad talks to whichever screen has focus, but always drives the controls. */
    @SuppressLint("RestrictedApi")
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val s = vm.state.value
        val screen = second
        return if (screen != null && s.dual && s.controlsOnSecond) screen.forwarded(event) else drive(event) { super.dispatchKeyEvent(it) }
    }

    /** A key pressed on the other screen. */
    @SuppressLint("RestrictedApi")
    fun forwarded(event: KeyEvent): Boolean { leaveTouchMode(event); return drive(event) { super.dispatchKeyEvent(it) } }

    /** A selects and B goes back on a gamepad. Y saves the log. */
    fun drive(event: KeyEvent, pass: (KeyEvent) -> Boolean): Boolean {
        val down = event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0
        // Any button skips the logo, and does nothing else.
        if (vm.state.value.splash) { if (down) vm.endSplash(); return true }
        when (event.keyCode) {
            KeyEvent.KEYCODE_BUTTON_A -> return pass(KeyEvent(event.downTime, event.eventTime, event.action, KeyEvent.KEYCODE_DPAD_CENTER, event.repeatCount))
            KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_BACK -> if (down && !vm.back()) { closeSecond(); moveTaskToBack(true) }
            KeyEvent.KEYCODE_BUTTON_Y -> if (down && vm.state.value.overlay == null) vm.export()
            KeyEvent.KEYCODE_BUTTON_X -> if (down && vm.state.value.dual) vm.swapScreens()
            else -> return pass(event)
        }
        return true
    }

    companion object {
        /** The app's main screen while it exists, for the other screen to share its state. */
        @SuppressLint("StaticFieldLeak")
        var now: MainActivity? = null
            private set
    }
}
