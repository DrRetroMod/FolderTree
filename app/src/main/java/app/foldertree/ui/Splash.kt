package app.foldertree.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import app.foldertree.R

/** The logo over everything when the app opens. The first time, it says what the app is for. Tapping it skips it. */
@Composable
fun Splash(showing: Boolean, first: Boolean, skip: () -> Unit) {
    AnimatedVisibility(showing, enter = EnterTransition.None, exit = fadeOut(tween(400))) {
        Box(
            Modifier.fillMaxSize().background(Ground).clickable(remember { MutableInteractionSource() }, null, onClick = skip),
            Alignment.Center,
        ) {
            Column(Modifier.padding(24.dp), Arrangement.spacedBy(16.dp), Alignment.CenterHorizontally) {
                Image(painterResource(R.drawable.mark), "FolderTree", Modifier.size(120.dp))
                Label("FolderTree", size = 34, bold = true)
                if (first) AnimatedVisibility(remember { MutableTransitionState(false).apply { targetState = true } }, enter = fadeIn(tween(600, delayMillis = 500))) {
                    Label("Maps your folders and saves them as a log", color = Muted, size = 15, lines = 2)
                }
            }
        }
    }
}
