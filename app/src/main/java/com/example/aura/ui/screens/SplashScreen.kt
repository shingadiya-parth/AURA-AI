package com.example.aura.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.aura.ui.components.AuraAmbientBackground
import com.example.aura.ui.components.AuraHeroOrb
import com.example.aura.ui.components.AuraOrbState
import com.example.ui.theme.AuraThemeTokens
import com.example.ui.theme.SoraFamily
import kotlinx.coroutines.delay

@Composable
fun SplashScreen(
    onFinished: () -> Unit
) {
    val aura = AuraThemeTokens.colors
    val scale = remember { Animatable(0.84f) }
    val alpha = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        alpha.animateTo(1f, animationSpec = tween(550, easing = FastOutSlowInEasing))
        scale.animateTo(1f, animationSpec = tween(650, easing = FastOutSlowInEasing))
        delay(850L)
        onFinished()
    }

    AuraAmbientBackground {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier
                    .alpha(alpha.value)
                    .scale(scale.value),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                AuraHeroOrb(
                    state = AuraOrbState.IDLE,
                    size = 196.dp,
                    showCenterLabel = false
                )
                Spacer(Modifier.height(22.dp))
                Text(
                    text = "AURA",
                    style = TextStyle(
                        fontFamily = SoraFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 40.sp,
                        letterSpacing = 6.sp,
                        brush = aura.primaryGradient
                    )
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Your voice AI phone operator",
                    style = MaterialTheme.typography.bodyMedium,
                    color = aura.textSecondary
                )
            }
        }
    }
}
