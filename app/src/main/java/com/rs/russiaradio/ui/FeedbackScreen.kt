package com.rs.russiaradio.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.rs.russiaradio.R
import com.rs.russiaradio.analytics.RadioAnalytics
import com.rs.russiaradio.feedback.FeedbackSender
import com.rs.russiaradio.ui.theme.Palette
import kotlinx.coroutines.launch

/**
 * "Ваш голос" — the feedback section (Nabeel's Addition 3).
 * Hero category is REQUEST A STATION: listener requests feed the
 * station catalogue directly. Submissions go to Cloud Firestore
 * (collection `feedback`, write-only from the app) via
 * [FeedbackSender]; when the write can't be confirmed the item is
 * queued on-device and the UI says so gently — the form never
 * blocks and never crashes.
 */

/** Entry card in the station list — prominent, never buried. */
@Composable
fun YourVoiceCard(onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Palette.CardSlate)
            .border(1.dp, Palette.AccentBlue.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(Palette.AccentBlue),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painterResource(R.drawable.ic_voice),
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(22.dp)
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                "Ваш голос",
                style = MaterialTheme.typography.titleMedium,
                color = Palette.TextPrimary
            )
            Text(
                "Запрос станции · сообщение о проблеме · идея",
                style = MaterialTheme.typography.bodyMedium
            )
        }
        Text("›", style = MaterialTheme.typography.headlineMedium, color = Palette.AccentBlue)
    }
}

private enum class SendState { EDITING, SENDING, SENT, QUEUED }

@Composable
fun FeedbackScreen(
    onClose: () -> Unit,
    source: String = FeedbackSender.SOURCE_YOUR_VOICE
) {
    BackHandler { onClose() }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // Arriving from the review funnel's NO path ("not enjoying") the
    // form opens on Report a Problem; the station-request door keeps
    // its usual default.
    val fromReviewPrompt = source == FeedbackSender.SOURCE_REVIEW_PROMPT

    var category by remember {
        mutableStateOf(
            if (fromReviewPrompt) FeedbackSender.CATEGORY_PROBLEM
            else FeedbackSender.CATEGORY_REQUEST
        )
    }
    var message by remember { mutableStateOf("") }
    var contact by remember { mutableStateOf("") }
    var state by remember { mutableStateOf(SendState.EDITING) }
    var showEmptyError by remember { mutableStateOf(false) }

    // Silently retry anything queued from an earlier visit.
    LaunchedEffect(Unit) {
        scope.launch { FeedbackSender.flushQueue(context) }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Palette.Background)
            // v3.2 polish: keep the header (close X + title) fully below
            // the status-bar strip — same fix as the paywall X.
            .statusBarsPadding()
    ) {
        // Header: back + title.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onClose) {
                Icon(
                    painterResource(R.drawable.ic_close),
                    contentDescription = "Isara",
                    tint = Palette.TextPrimary,
                    modifier = Modifier.size(24.dp)
                )
            }
            Text("Ваш голос", style = MaterialTheme.typography.headlineSmall)
        }

        if (state == SendState.SENT) {
            ThankYouState(
                onSendAnother = {
                    category = if (fromReviewPrompt) FeedbackSender.CATEGORY_PROBLEM
                    else FeedbackSender.CATEGORY_REQUEST
                    message = ""
                    contact = ""
                    showEmptyError = false
                    state = SendState.EDITING
                },
                onDone = onClose
            )
            return@Column
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
        ) {
            Text(
                if (fromReviewPrompt) "Расскажите, что нам исправить"
                else "Расскажите, что вы хотите слушать",
                style = MaterialTheme.typography.titleLarge,
                color = Palette.TextPrimary
            )
            Spacer(Modifier.height(4.dp))
            Text(
                if (fromReviewPrompt)
                    "Если приложение работает не так, как вы ожидали, — приносим извинения. Опишите проблему, и мы её исправим."
                else
                    "Есть любимая станция, которой здесь нет? Напишите её название — запросы слушателей попадают прямо в наш список.",
                style = MaterialTheme.typography.bodyMedium,
                color = Palette.TextMuted
            )
            Spacer(Modifier.height(18.dp))

            Text(
                "О чём это?",
                style = MaterialTheme.typography.bodyMedium,
                color = Palette.TextMuted
            )
            Spacer(Modifier.height(8.dp))
            CategoryRow(
                label = "Запрос станции",
                selected = category == FeedbackSender.CATEGORY_REQUEST
            ) { category = FeedbackSender.CATEGORY_REQUEST }
            Spacer(Modifier.height(8.dp))
            CategoryRow(
                label = "Сообщить о проблеме",
                selected = category == FeedbackSender.CATEGORY_PROBLEM
            ) { category = FeedbackSender.CATEGORY_PROBLEM }
            Spacer(Modifier.height(8.dp))
            CategoryRow(
                label = "Ideya",
                selected = category == FeedbackSender.CATEGORY_IDEA
            ) { category = FeedbackSender.CATEGORY_IDEA }

            Spacer(Modifier.height(18.dp))
            val (fieldLabel, fieldHint) = when (category) {
                FeedbackSender.CATEGORY_REQUEST ->
                    "Какую станцию вы хотите?" to "Название станции, город или частота — что знаете"
                FeedbackSender.CATEGORY_PROBLEM ->
                    "Что случилось?" to "Опишите, что случилось…"
                else ->
                    "Ваша идея" to "Что сделает приложение лучше для вас?"
            }
            Text(fieldLabel, style = MaterialTheme.typography.bodyMedium, color = Palette.TextMuted)
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = message,
                onValueChange = { message = it; showEmptyError = false },
                placeholder = { Text(fieldHint, color = Palette.TextMuted) },
                minLines = 4,
                maxLines = 7,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = fieldColors()
            )
            if (showEmptyError) {
                Spacer(Modifier.height(6.dp))
                Text(
                    "Напишите сначала несколько слов, пожалуйста.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Palette.Danger
                )
            }

            Spacer(Modifier.height(16.dp))
            Text(
                "Как мы можем с вами связаться? (необязательно)",
                style = MaterialTheme.typography.bodyMedium,
                color = Palette.TextMuted
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = contact,
                onValueChange = { contact = it },
                placeholder = { Text("Электронная почта или телефон — только если хотите ответ", color = Palette.TextMuted) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = fieldColors()
            )

            if (state == SendState.QUEUED) {
                Spacer(Modifier.height(14.dp))
                Text(
                    "Не удалось отправить сейчас — сообщение безопасно сохранено в вашем телефоне, и мы попробуем снова. Проверьте соединение и нажмите «Попробовать снова».",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Palette.Gold
                )
            }

            Spacer(Modifier.height(22.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .clip(CircleShape)
                    .background(Palette.AccentBlue)
                    .clickable(enabled = state != SendState.SENDING) {
                        if (message.isBlank()) {
                            showEmptyError = true
                            return@clickable
                        }
                        if (state == SendState.QUEUED) {
                            // The submission is already queued — retry
                            // delivery instead of sending a duplicate.
                            state = SendState.SENDING
                            scope.launch {
                                FeedbackSender.flushQueue(context)
                                state = if (FeedbackSender.pendingCount(context) == 0)
                                    SendState.SENT else SendState.QUEUED
                            }
                        } else {
                            state = SendState.SENDING
                            val sentCategory = category
                            val sentMessage = message.trim()
                            val sentContact = contact.trim()
                            scope.launch {
                                val delivered = FeedbackSender.submit(
                                    context, sentCategory, sentMessage, sentContact, source
                                )
                                RadioAnalytics.feedbackSubmit(sentCategory, delivered)
                                state = if (delivered) SendState.SENT else SendState.QUEUED
                            }
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                if (state == SendState.SENDING) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        color = Color.White,
                        strokeWidth = 2.5.dp
                    )
                } else {
                    Text(
                        if (state == SendState.QUEUED) "Попробовать снова" else "Отправить нашей команде",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            Spacer(Modifier.height(28.dp))
        }
    }
}

/** Full-width selectable category row (radio style, rose when active). */
@Composable
private fun CategoryRow(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(if (selected) Palette.PlayingTint else Palette.CardSlate)
            .border(
                1.dp,
                if (selected) Palette.AccentBlue else Palette.GlassBorder,
                RoundedCornerShape(16.dp)
            )
            .clickable { onClick() }
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(20.dp)
                .clip(CircleShape)
                .border(
                    2.dp,
                    if (selected) Palette.AccentBlue else Palette.TextMuted,
                    CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            if (selected) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(Palette.AccentBlue)
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        Text(
            label,
            style = MaterialTheme.typography.bodyLarge,
            color = if (selected) Palette.TextPrimary else Palette.TextMuted
        )
    }
}

/** The confirmed-write thank-you state (Nabeel's copy). */
@Composable
private fun ThankYouState(onSendAnother: () -> Unit, onDone: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.height(56.dp))
        Box(
            modifier = Modifier
                .size(84.dp)
                .clip(CircleShape)
                .background(Palette.AccentBlue),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painterResource(R.drawable.ic_check),
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(40.dp)
            )
        }
        Spacer(Modifier.height(20.dp))
        Text(
            "Salamat!",
            style = MaterialTheme.typography.headlineMedium,
            color = Palette.TextPrimary
        )
        Spacer(Modifier.height(10.dp))
        Text(
            "Ваш запрос поступает прямо нашей команде — новые станции появляются в приложении автоматически, обновление не требуется.",
            style = MaterialTheme.typography.bodyLarge,
            color = Palette.TextMuted,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(30.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp)
                .clip(CircleShape)
                .background(Palette.AccentBlue)
                .clickable { onDone() },
            contentAlignment = Alignment.Center
        ) {
            Text(
                "OK",
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
                fontWeight = FontWeight.Bold
            )
        }
        Spacer(Modifier.height(12.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .clickable { onSendAnother() },
            contentAlignment = Alignment.Center
        ) {
            Text(
                "Отправить ещё одно",
                style = MaterialTheme.typography.bodyLarge,
                color = Palette.AccentBlue
            )
        }
    }
}

@Composable
private fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = Palette.TextPrimary,
    unfocusedTextColor = Palette.TextPrimary,
    focusedBorderColor = Palette.AccentBlue,
    unfocusedBorderColor = Palette.GlassBorder,
    focusedContainerColor = Palette.NavyMid,
    unfocusedContainerColor = Palette.NavyMid,
    cursorColor = Palette.AccentBlue
)
