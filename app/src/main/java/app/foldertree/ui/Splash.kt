package app.foldertree.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import app.foldertree.R

/** The logo over everything when the app opens. The first time, it says what the app is for. Tapping it skips it. */
@Composable
fun Splash(showing: Boolean, first: Boolean, skip: () -> Unit) {
    AnimatedVisibility(showing, enter = EnterTransition.None, exit = fadeOut(tween(400))) {
        Box(
            Modifier.fillMaxSize().background(Ground).clickable(remember { MutableInteractionSource() }, null, onClick = skip),
            Alignment.Center,
        ) {
            Column(Modifier.padding(16.dp), Arrangement.spacedBy(20.dp), Alignment.CenterHorizontally) {
                Logo(bigIcon())
                if (first) AnimatedVisibility(remember { MutableTransitionState(false).apply { targetState = true } }, enter = fadeIn(tween(600, delayMillis = 500))) {
                    Label("Maps your folders and saves them as a log", color = Muted, size = 15, lines = 2)
                }
            }
        }
    }
}

/**
 * The app icon with the name beside it. CoverRelay, SaveSwap, DropRelay and FolderTree all use these proportions, so
 * change them together: the gap is 0.18 of the icon, and the name is 0.605 of it, in the system's bold.
 */
@Composable
fun Logo(icon: Dp, modifier: Modifier = Modifier) = Row(modifier, Arrangement.spacedBy(icon * 0.18f), Alignment.CenterVertically) {
    AppIcon(icon)
    val size = with(LocalDensity.current) { (icon * 0.605f).toSp() }
    Text("FolderTree", color = Ink, fontSize = size, fontWeight = FontWeight.Bold, letterSpacing = (-0.02).em, maxLines = 1, softWrap = false)
}

/** The mark on its tile, as on the home screen. The thin edge shows the tile on a dark background. */
@Composable
fun AppIcon(size: Dp) {
    val tile = RoundedCornerShape(size * 0.219f)
    Box(Modifier.size(size).background(colorResource(R.color.logo_tile), tile).border(1.dp, Raised, tile), Alignment.Center) {
        Image(painterResource(R.drawable.mark), null, Modifier.size(size * 0.643f))
    }
}

/** The icon's size when the logo has the screen to itself: it goes by the width, so it fills a small screen as well as a big one. */
@Composable
private fun bigIcon() = (LocalConfiguration.current.screenWidthDp.dp * 0.19f).coerceIn(60.dp, 180.dp)
