package com.rs.russiaradio.premium

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.rs.russiaradio.R
import com.rs.russiaradio.analytics.RadioAnalytics
import com.rs.russiaradio.ui.theme.SunBand
import com.rs.russiaradio.ui.theme.Palette

/**
 * Premium paywall: FULL SCREEN, Sleep Fan's proven conversion structure
 * in FM's design language — hero, outcome headline, five benefit rows,
 * two plan cards (annual pre-selected, framed per-month against the
 * monthly anchor, savings badge computed from real prices), then a
 * PINNED purchase block (CTA + honest renewal disclosure + trust row +
 * restore) that never scrolls away.
 *
 * Every price/trial string comes from [PlanOffer] (real RevenueCat data
 * with config fallbacks): a null or blank value can never reach this UI,
 * and nothing is claimed that the data doesn't back — the quality
 * benefit is worded as the mechanism it is, and there is no ratings
 * social proof because this fresh listing has none yet.
 *
 * Back = close, always (BackHandler) — the paywall can never exit the app.
 */
@Composable
fun PaywallScreen(
    offers: List<PlanOffer>,
    source: String,
    onDismiss: () -> Unit,
    onSubscribe: (PlanOffer) -> Unit,
    onRestore: () -> Unit
) {
    var selectedPlan by remember { mutableStateOf(Plan.ANNUAL) }
    val selected = offers.firstOrNull { it.plan == selectedPlan } ?: offers.firstOrNull()
    // Device-language rule: every paywall string resolves through
    // PaywallStrings (phone's language first, market Russian fallback).
    val s = PaywallStrings.current()

    BackHandler { onDismiss() }

    // Funnel: one paywall_view per presentation, tagged with its trigger.
    LaunchedEffect(Unit) { RadioAnalytics.paywallView(source) }

    // Fluid entrance: fade + gentle rise, same motion language as the app.
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    val enter by animateFloatAsState(
        targetValue = if (shown) 1f else 0f,
        animationSpec = com.rs.russiaradio.ui.theme.MotionTokens.springSpec(),
        label = "paywallEnter"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Palette.Background)
            .graphicsLayer {
                alpha = enter
                translationY = (1f - enter) * 48.dp.toPx()
            }
    ) {
        // Meander band behind the hero — the theme's cultural
        // signature on the paywall too, at whisper alpha.
        SunBand(
            modifier = Modifier
                .fillMaxWidth()
                .height(150.dp)
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 560.dp)
                // v3.2: the close X sat INSIDE the status-bar strip
                // (flagged in the v3.1 fixes report) — the whole
                // paywall column now starts fully below it.
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // ---- scrolling value stack ----
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // close — always visible, top-left
                Row(Modifier.fillMaxWidth().padding(top = 10.dp)) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.14f))
                            .clickable { onDismiss() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_close),
                            contentDescription = s.closeDesc,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(Modifier.weight(1f))
                }

                Spacer(Modifier.height(6.dp))
                HeroCrown()
                Spacer(Modifier.height(14.dp))

                Text(
                    "Радио Россия FM Live Premium",
                    style = MaterialTheme.typography.headlineLarge,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    s.heroSubtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Palette.TextMuted,
                    textAlign = TextAlign.Center
                )

                Spacer(Modifier.height(18.dp))

                // benefits: the four premium features, strongest first
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    BenefitRow(
                        iconRes = R.drawable.ic_check,
                        title = s.benefit1Title,
                        sub = s.benefit1Sub
                    )
                    BenefitRow(
                        iconRes = R.drawable.ic_hq,
                        title = s.benefit2Title,
                        sub = s.benefit2Sub
                    )
                    BenefitRow(
                        iconRes = R.drawable.ic_add,
                        title = s.benefit3Title,
                        sub = s.benefit3Sub
                    )
                    BenefitRow(
                        iconRes = R.drawable.ic_timer,
                        title = s.benefit4Title,
                        sub = s.benefit4Sub
                    )
                }

                Spacer(Modifier.height(18.dp))

                // plan cards: Annual (pre-selected, framed per-month) then Monthly (the anchor)
                offers.forEach { offer ->
                    PlanRow(
                        offer = offer,
                        selected = offer.plan == selectedPlan,
                        onClick = {
                            if (selectedPlan != offer.plan) {
                                selectedPlan = offer.plan
                                RadioAnalytics.planSelected(
                                    if (offer.plan == Plan.ANNUAL) "annual" else "monthly"
                                )
                            }
                        }
                    )
                    Spacer(Modifier.height(8.dp))
                }
                Spacer(Modifier.height(8.dp))
            }

            // ---- pinned purchase block ----
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .padding(bottom = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (selected != null) {
                    // Primary CTA (Playbook §4): 52dp tall, flat accent,
                    // Label L, full width, sticky in the pinned block.
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .clip(RoundedCornerShape(50))
                            .background(Palette.AccentBlue)
                            .clickable { onSubscribe(selected) },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            selected.buttonText,
                            color = Color.White,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Spacer(Modifier.height(10.dp))
                    // Honest renewal disclosure, built only from real offer data.
                    Text(
                        text = disclosureLine(selected),
                        color = Palette.TextMuted,
                        style = MaterialTheme.typography.bodyMedium,
                        textAlign = TextAlign.Center
                    )
                }

                Spacer(Modifier.height(10.dp))
                // trust row
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        painter = painterResource(R.drawable.ic_lock),
                        contentDescription = null,
                        tint = Palette.TextMuted,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(Modifier.size(6.dp))
                    Text(
                        s.securePayment,
                        color = Palette.TextMuted,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        "  ·  ",
                        color = Palette.TextMuted,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        s.cancelAnytime,
                        color = Palette.TextMuted,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }

                Spacer(Modifier.height(8.dp))
                Text(
                    s.restoreLine,
                    color = Palette.Gold,
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier
                        .clickable { onRestore() }
                        .padding(6.dp)
                )
            }
        }
    }
}

/** Gold crown inside a glass disc — the premium hero motif. */
@Composable
private fun HeroCrown() {
    Box(
        modifier = Modifier
            .size(94.dp)
            .clip(CircleShape)
            .background(Palette.CardSlate)
            .border(1.dp, Palette.GlassBorder, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_crown),
            contentDescription = null,
            tint = Palette.Gold,
            modifier = Modifier.size(46.dp)
        )
    }
}

@Composable
private fun BenefitRow(iconRes: Int, title: String, sub: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(Palette.CardSlate)
                .border(1.dp, Palette.GlassBorder, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = Palette.Gold,
                modifier = Modifier.size(22.dp)
            )
        }
        Spacer(Modifier.size(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                sub,
                color = Palette.TextMuted,
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }
}

@Composable
private fun PlanRow(offer: PlanOffer, selected: Boolean, onClick: () -> Unit) {
    val s = PaywallStrings.current()
    // Annual is framed by its per-month equivalent (the anchor pattern);
    // Monthly's own price IS its per-month price.
    // While the store price is unavailable (blank priceText) the card
    // shows a neutral dash — never an invented amount.
    val hasPrice = offer.priceText.isNotBlank()
    val bigPrice = when {
        offer.plan == Plan.ANNUAL && offer.perMonthText != null ->
            offer.perMonthText.substringBefore("/") to s.periodMonth
        hasPrice -> offer.priceText to offer.periodText
        else -> "—" to ""
    }
    val billedNote = when {
        offer.plan == Plan.ANNUAL && hasPrice -> s.billedAnnual(offer.priceText)
        offer.plan == Plan.ANNUAL -> s.billedAnnualPlain
        else -> s.billedMonthly
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(if (selected) Palette.PillSlate else Palette.CardSlate)
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) Palette.AccentBlue else Palette.GlassBorder,
                shape = RoundedCornerShape(16.dp)
            )
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // radio
        Box(
            modifier = Modifier
                .size(22.dp)
                .clip(CircleShape)
                .border(2.dp, if (selected) Palette.AccentBlue else Palette.TextMuted, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            if (selected) {
                Box(
                    modifier = Modifier
                        .size(11.dp)
                        .clip(CircleShape)
                        .background(Palette.AccentBlue)
                )
            }
        }
        Spacer(Modifier.size(13.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (offer.plan == Plan.ANNUAL) s.planAnnual else s.planMonthly,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                if (offer.badge != null) {
                    Spacer(Modifier.size(9.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(Palette.Gold)
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(
                            offer.badge,
                            color = Palette.NavyDeep,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
            Text(billedNote, color = Palette.TextMuted, style = MaterialTheme.typography.bodyMedium)
        }
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                bigPrice.first,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                bigPrice.second,
                color = Palette.TextMuted,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(bottom = 2.dp)
            )
        }
    }
}

/**
 * Renewal disclosure under the CTA, assembled only from the selected
 * offer's real fields. When a genuine free trial exists on the offer it
 * is named (with its real length); otherwise the line is a plain
 * price + auto-renew statement. Nothing is ever claimed that the store
 * offer does not contain.
 */
private fun disclosureLine(offer: PlanOffer): String {
    val s = PaywallStrings.current()
    // No store price yet: renewal terms only, no amount is shown.
    if (offer.priceText.isBlank()) return s.renewalNoPrice
    val price = "${offer.priceText}${offer.periodText}"
    return if (offer.trialText != null) {
        s.disclosureTrial(offer.trialText, price)
    } else {
        s.disclosurePlain(price)
    }
}
