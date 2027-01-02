package app.simplifymy.gallery.ui.component

import android.view.KeyEvent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState

/** Keys on the number pad: 1 Photos, 3 Folders, * search, Menu or a held # for options. */
object KeypadKeys {
    private val handlers = mutableListOf<(KeyEvent) -> Boolean>()

    fun add(handler: (KeyEvent) -> Boolean) { handlers.add(handler) }

    fun remove(handler: (KeyEvent) -> Boolean) { handlers.remove(handler) }

    /** As if the Menu key were pressed, for the key hint box. */
    fun openMenu() {
        dispatch(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MENU))
    }

    /** The handler added last, so the one on the newest screen, gets the key first. */
    fun dispatch(event: KeyEvent): Boolean = handlers.asReversed().toList().any { it(event) }
}

fun KeyEvent.asksForMenu(): Boolean =
    (keyCode == KeyEvent.KEYCODE_MENU && repeatCount == 0) || (keyCode == KeyEvent.KEYCODE_POUND && repeatCount == 1)

@Composable
fun OnKeypadKey(handler: (KeyEvent) -> Boolean) {
    val latest by rememberUpdatedState(handler)
    DisposableEffect(Unit) {
        val registered: (KeyEvent) -> Boolean = { latest(it) }
        KeypadKeys.add(registered)
        onDispose { KeypadKeys.remove(registered) }
    }
}
