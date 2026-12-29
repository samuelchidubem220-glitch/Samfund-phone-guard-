package com.example.ui.screens

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.components.BundledAssetImage
import com.example.ui.components.GlassCard
import com.example.ui.components.PhoneGuardBackground
import com.example.ui.components.PhoneGuardLogoMark
import com.example.ui.components.PrimaryEmeraldButton
import com.example.ui.theme.EmeraldBright
import com.example.ui.theme.EmeraldContainer
import com.example.ui.theme.NavyDeep
import com.example.ui.theme.NavyOutline
import com.example.ui.theme.SkyInfo
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.launch

private data class OnboardingPage(
    val badge: String,
    val title: String,
    val description: String,
    val icon: ImageVector,
    val highlight: String,
)

private val onboardingPages = listOf(
    OnboardingPage(
        badge = "ANTI-THEFT & RECOVERY",
        title = "Protect Every Device You Own",
        description = "SAMFUND PHONE GUARD helps you locate, verify, and recover lost or stolen Android phones with a calm, modern security console.",
        icon = Icons.Filled.VerifiedUser,
        highlight = "Consent-first device registration & owner PIN checks.",
    ),
    OnboardingPage(
        badge = "TRANSPARENT LOCATION",
        title = "Honest, Permission-Based Tracking",
        description = "Foreground GPS updates work only while the phone is powered on, connected to the internet, and has location enabled. Offline phones display their last known position.",
        icon = Icons.Filled.LocationOn,
        highlight = "No covert tracking. Zero hidden monitoring.",
    ),
    OnboardingPage(
        badge = "FAST INCIDENT RESPONSE",
        title = "Verify, Lock & Report Quickly",
        description = "Guard sensitive actions behind your 4-digit owner verification PIN, record check-in history, and generate ready-to-share recovery reports.",
        icon = Icons.Filled.Lock,
        highlight = "Uses real Android GPS with explicit owner permission.",
    ),
)

@Composable
fun WelcomeScreen(
    onGetStarted: () -> Unit,
    onSkip: () -> Unit,
) {
    val pagerState = rememberPagerState(pageCount = { onboardingPages.size })
    val scope = rememberCoroutineScope()

    PhoneGuardBackground {
        // Atmospheric top hero artwork with gradient fade into dark navy
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(430.dp)
        ) {
            BundledAssetImage(
                resId = R.drawable.img_onboarding_shield,
                contentDescription = "Glowing emerald security shield protecting an Android smartphone",
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                NavyDeep.copy(alpha = 0.25f),
                                NavyDeep.copy(alpha = 0.15f),
                                NavyDeep.copy(alpha = 0.85f),
                                NavyDeep,
                            )
                        )
                    )
            )
        }

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .align(Alignment.Center),
            contentAlignment = Alignment.TopCenter,
        ) {
            val minContentHeight = maxHeight
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp)
                    .heightIn(min = minContentHeight)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                // Top Brand Bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        PhoneGuardLogoMark(size = 42.dp)
                        Column {
                            Text(
                                text = "SAMFUND PHONE GUARD",
                                style = MaterialTheme.typography.labelLarge,
                                color = TextPrimary,
                            )
                            Text(
                                text = "by SAMFUND GADGETS",
                                style = MaterialTheme.typography.labelSmall,
                                color = EmeraldBright,
                            )
                        }
                    }
                    TextButton(
                        onClick = onSkip,
                        modifier = Modifier.testTag("onboarding_skip_button"),
                    ) {
                        Text(
                            text = "Skip",
                            color = TextSecondary,
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {

            // Pager Content
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxWidth(),
            ) { pageIndex ->
                val page = onboardingPages[pageIndex]
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(EmeraldContainer.copy(alpha = 0.88f))
                            .border(1.dp, EmeraldBright.copy(alpha = 0.35f), RoundedCornerShape(50))
                            .padding(horizontal = 12.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = page.icon,
                            contentDescription = null,
                            tint = EmeraldBright,
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = page.badge,
                            style = MaterialTheme.typography.labelSmall,
                            color = EmeraldBright,
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = page.title,
                        style = MaterialTheme.typography.displayMedium,
                        color = TextPrimary,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = page.description,
                        style = MaterialTheme.typography.bodyLarge,
                        color = TextSecondary,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(14.dp))
                    GlassCard(
                        backgroundColor = NavyDeep.copy(alpha = 0.72f),
                        borderColor = NavyOutline,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(if (pageIndex == 1) SkyInfo else EmeraldBright)
                            )
                            Text(
                                text = page.highlight,
                                style = MaterialTheme.typography.bodySmall,
                                color = TextPrimary,
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(22.dp))

            // Page indicators
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                repeat(onboardingPages.size) { idx ->
                    val active = pagerState.currentPage == idx
                    val width by animateDpAsState(if (active) 28.dp else 8.dp, label = "pager_dot")
                    Box(
                        modifier = Modifier
                            .height(8.dp)
                            .width(width)
                            .clip(CircleShape)
                            .background(if (active) EmeraldBright else TextMuted.copy(alpha = 0.4f))
                    )
                }
            }

            Spacer(Modifier.height(22.dp))

            val isLastPage = pagerState.currentPage == onboardingPages.lastIndex
            PrimaryEmeraldButton(
                text = if (isLastPage) "Get Started" else "Continue",
                icon = Icons.AutoMirrored.Filled.ArrowForward,
                onClick = {
                    if (isLastPage) {
                        onGetStarted()
                    } else {
                        scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("onboarding_primary_button"),
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = "Your phone can only be located while powered on and connected.",
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFF88A0BD),
                textAlign = TextAlign.Center,
            )
                Spacer(Modifier.height(6.dp))
                }
            }
        }
    }
}
