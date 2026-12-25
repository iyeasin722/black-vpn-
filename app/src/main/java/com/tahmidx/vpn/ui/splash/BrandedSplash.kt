package com.tahmidx.vpn.ui.splash

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.tahmidx.vpn.R

private const val SPLASH_HOLD_MILLIS = 120L
private const val SPLASH_FADE_MILLIS = 360

/**
 * Branded hand-off after the system splash.
 *
 * The Android 12+ system splash already shows the same mark on the same field,
 * so this overlay continues that frame instead of introducing a second screen:
 * the logo is held briefly, then fades and scales out while the app content
 * fades in. Total added motion stays under 500 ms and is removed entirely when
 * the user prefers reduced motion.
 */
@Composable
fun BrandedSplashHost(
    reduceMotion: Boolean,
    content: @Composable () -> Unit,
) {
    var visible by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        if (!reduceMotion) {
            kotlinx.coroutines.delay(SPLASH_HOLD_MILLIS)
        } else {
            kotlinx.coroutines.delay(40)
        }
        visible = false
    }

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        content()

        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(tween(if (reduceMotion) 0 else 220)) +
                scaleIn(
                    initialScale = 0.94f,
                    animationSpec = tween(if (reduceMotion) 0 else 220),
                ),
            exit = fadeOut(tween(if (reduceMotion) 0 else SPLASH_FADE_MILLIS)) +
                scaleOut(
                    targetScale = 1.04f,
                    animationSpec = tween(if (reduceMotion) 0 else SPLASH_FADE_MILLIS),
                ),
        ) {
            SplashMark()
        }
    }
}

@Composable
private fun SplashMark() {
    Box(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painterResource(R.drawable.ic_home_brand),
            contentDescription = null,
            modifier = Modifier
                .size(136.dp)
                .clip(RoundedCornerShape(32.dp)),
        )
    }
}
