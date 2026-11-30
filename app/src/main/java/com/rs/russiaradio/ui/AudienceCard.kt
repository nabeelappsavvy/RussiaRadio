package com.rs.russiaradio.ui

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.rs.russiaradio.R
import com.rs.russiaradio.analytics.RadioAnalytics
import com.rs.russiaradio.feedback.AudienceSender
import com.rs.russiaradio.ui.theme.Palette
import kotlinx.coroutines.launch

/**
 * Owned-audience card (DATA-PLAN.md §4 — Nabeel's owned-audience
 * lever, 2026-11-29): an OPTIONAL email capture framed as favourites
 * sync. Renders only when [eligible] (the user has ≥ 1 favourite, so
 * the sync framing is true) and only until answered — submit or
 * dismiss retires it permanently (local flag). Never a dialog, never
 * a gate: every feature works identically without it.
 */
@Composable
fun AudienceCard(eligible: Boolean, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val prefs = remember {
        context.getSharedPreferences("russia_audience_prefs", Context.MODE_PRIVATE)
    }
    var answered by remember { mutableStateOf(prefs.getBoolean("answered", false)) }
    if (!eligible || answered) return

    val scope = rememberCoroutineScope()
    var email by remember { mutableStateOf("") }
    var error by remember { mutableStateOf(false) }
    var thanked by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        RadioAnalytics.audienceCardShown()
        // Retry any queued signup from an earlier session, silently.
        scope.launch { AudienceSender.flushQueue(context) }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Palette.CardSlate)
            .border(1.dp, Palette.GlassBorder, RoundedCornerShape(16.dp))
            .padding(14.dp)
    ) {
        if (thanked) {
            Text(
                "Спасибо! Ваше избранное будет синхронизироваться между устройствами 🎧",
                style = MaterialTheme.typography.titleSmall,
                color = Palette.Gold
            )
            return@Column
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Синхронизация избранного", style = MaterialTheme.typography.titleSmall)
                Text(
                    "Укажите электронную почту, чтобы синхронизировать любимые станции между устройствами.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Palette.TextMuted
                )
            }
            IconButton(onClick = {
                prefs.edit().putBoolean("answered", true).apply()
                answered = true
                RadioAnalytics.audienceCardDismissed()
            }) {
                Icon(
                    painterResource(R.drawable.ic_close),
                    contentDescription = "Закрыть",
                    tint = Palette.TextMuted,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = email,
                onValueChange = { email = it; error = false },
                placeholder = { Text("Электронная почта", color = Palette.TextMuted) },
                singleLine = true,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Palette.TextPrimary,
                    unfocusedTextColor = Palette.TextPrimary,
                    focusedBorderColor = Palette.AccentBlue,
                    unfocusedBorderColor = Palette.GlassBorder,
                    focusedContainerColor = Palette.NavyMid,
                    unfocusedContainerColor = Palette.NavyMid,
                    cursorColor = Palette.AccentBlue
                )
            )
            Spacer(Modifier.width(10.dp))
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Palette.AccentBlue)
                    .clickable {
                        val clean = email.trim()
                        if (!clean.contains("@") || !clean.contains(".")) {
                            error = true
                        } else {
                            prefs.edit().putBoolean("answered", true).apply()
                            RadioAnalytics.audienceEmailSubmit()
                            scope.launch { AudienceSender.submit(context, clean) }
                            thanked = true
                        }
                    }
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    "Синхронизировать",
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        if (error) {
            Spacer(Modifier.height(6.dp))
            Text(
                "Укажите действительную электронную почту.",
                style = MaterialTheme.typography.bodyMedium,
                color = Palette.Danger
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "Регистрируясь, вы соглашаетесь получать советы и новости наших приложений. Никакого спама — отписаться можно в любое время.",
            style = MaterialTheme.typography.bodySmall,
            color = Palette.TextMuted
        )
    }
}
