package com.salman.herbalencyclopedia.ui.screens.semo

import android.content.Intent
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.filled.Check
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Eco
import androidx.compose.material.icons.filled.IosShare
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.salman.herbalencyclopedia.ui.util.tr
import com.salman.herbalencyclopedia.data.ai.HerbAssistant
import com.salman.herbalencyclopedia.data.ai.SemoPipeline
import com.salman.herbalencyclopedia.data.ai.SemoReplyPolicy
import com.salman.herbalencyclopedia.data.ai.TrainedExample
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import com.salman.herbalencyclopedia.data.search.Grounding
import com.salman.herbalencyclopedia.data.search.GroundedPoint
import com.salman.herbalencyclopedia.data.search.HybridSearch
import com.salman.herbalencyclopedia.data.search.NameSuggester
import com.salman.herbalencyclopedia.data.search.SearchTuning
import com.salman.herbalencyclopedia.data.search.SourceRef
import com.salman.herbalencyclopedia.ui.theme.LocalPerformanceMode
import com.salman.herbalencyclopedia.data.model.Blend
import com.salman.herbalencyclopedia.data.model.Herb
import com.salman.herbalencyclopedia.data.model.WebHerb
import com.salman.herbalencyclopedia.ui.components.GlassIconButton
import com.salman.herbalencyclopedia.ui.components.GlassTopBar
import com.salman.herbalencyclopedia.ui.theme.AppMotion
import com.salman.herbalencyclopedia.ui.theme.rememberSmoothMotionAllowed
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val MAX_ATTACHED = 3

private val thinkingPhrasePool = listOf(
    "أممم، حسناً، دعني أفكر وأبحث في الموسوعة 🌿",
    "لحظة، سأبحث في بيانات الموسوعة عن أفضل إجابة لك 🔎",
    "حسناً، دعني أراجع كل ما لدي عن هذا في الموسوعة 🌿",
    "طيب، سأبحث بعمق في الموسوعة قبل أن أجيبك 🔎"
)

/** Conversation holder owned by the ViewModel. History is capped; it is not persisted across process death. */
class SemoConversation {
    private var stored by androidx.compose.runtime.mutableStateOf(listOf<ChatMessage>())

    var messages: List<ChatMessage>
        get() = stored
        set(value) { stored = if (value.size > MAX_MESSAGES) value.takeLast(MAX_MESSAGES) else value }

    var focusHerbs: List<Herb> by androidx.compose.runtime.mutableStateOf(emptyList())

    fun clear() {
        stored = emptyList()
        focusHerbs = emptyList()
    }

    private companion object { const val MAX_MESSAGES = 100 }
}

data class ChatMessage(
    val text: String,
    val isUser: Boolean,
    val sourceQuestion: String = "",
    val learnable: Boolean = false,
    val feedback: Boolean? = null,

    val isPlaceholder: Boolean = false,
    val sources: List<SourceRef> = emptyList(),
    val fullText: String? = null,
    val expanded: Boolean = false,
    val suggestions: List<String> = emptyList(),
    val streaming: Boolean = false,
    val streamed: Boolean = false,
    val id: Long = System.nanoTime()
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SemoAssistantScreen(
    conversation: SemoConversation = remember { SemoConversation() },
    herbs: List<Herb>,
    onBack: () -> Unit,

    blends: List<Blend> = emptyList(),

    onAutoLearnedExamplesChange: (List<TrainedExample>) -> Unit = {},

    onFeedbackRecorded: (question: String, answer: String, helpful: Boolean) -> Unit = { _, _, _ -> },

    webHerbs: List<WebHerb> = emptyList(),
    onWebHerbLearned: (WebHerb) -> Unit = {},
    onUnanswered: (String) -> Unit = {},
    onOpenHerb: (String) -> Unit = {}
) {
    // Presentation-layer guard: unapproved web herbs can never reach Semo, even if a caller passes them.
    val allHerbs = remember(herbs, webHerbs) { herbs + webHerbs.filter { it.approved }.mapNotNull { it.toHerb() } }
    var attachedIds by remember { mutableStateOf<List<String>>(emptyList()) }
    val attached = attachedIds.mapNotNull { id -> herbs.firstOrNull { it.id == id } }
    var showAttachPicker by remember { mutableStateOf(false) }

    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val smoothAllowed = rememberSmoothMotionAllowed()

    // Conversation state lives in the ViewModel-owned holder so it survives navigation to a herb and back.
    var messages by conversation::messages
    var isThinking by remember { mutableStateOf(false) }
    var inputText by remember { mutableStateOf("") }
    val chatListState = androidx.compose.foundation.lazy.rememberLazyListState()

    var focusHerbs by conversation::focusHerbs

    LaunchedEffect(Unit) {
        // A response that was in flight when the screen left composition can never complete: clean it up.
        if (messages.any { it.isPlaceholder || it.streaming }) {
            messages = messages.filterNot { it.isPlaceholder }
                .map { if (it.streaming) it.copy(streaming = false, streamed = true) else it }
        }
    }

    fun sendMessage(raw: String) {
        val question = raw.trim()
        if (question.isBlank() || isThinking) return
        messages = messages + ChatMessage(question, isUser = true)
        inputText = ""
        isThinking = true
        val failureHandler = CoroutineExceptionHandler { _, _ ->
            isThinking = false
            messages = messages.filterNot { it.isPlaceholder } + ChatMessage(
                text = SemoReplyPolicy.NOT_ENOUGH_INFO,
                isUser = false
            )
        }
        scope.launch(failureHandler) {
            val showThinkingBubble = withContext(Dispatchers.Default) {
                HerbAssistant.needsThinking(question)
            }
            var thinkingMessageId: Long? = null
            if (showThinkingBubble) {
                val placeholder = ChatMessage(
                    text = thinkingPhrasePool.random(),
                    isUser = false,
                    isPlaceholder = true
                )
                thinkingMessageId = placeholder.id
                messages = messages + placeholder
            }
            val result = SemoPipeline.run(
                SemoPipeline.Request(
                    question = question,
                    showThinkingBubble = showThinkingBubble,
                    attached = attached,
                    allHerbs = allHerbs,
                    blends = blends,
                    focusHerbs = focusHerbs,
                    context = context
                ),
                SemoPipeline.Hooks(onUnanswered = onUnanswered)
            )
            focusHerbs = result.focusHerbs
            val reply = result.reply
            val shaped = result.shaped
            val replySources = result.sources
            val nameSuggestions = result.suggestions

            messages = if (thinkingMessageId != null) {
                messages.map { msg ->
                    if (msg.id == thinkingMessageId) {
                        msg.copy(
                            text = shaped.shortText,
                            fullText = shaped.fullText,
                            sources = replySources,
                            suggestions = nameSuggestions,
                            sourceQuestion = question,
                            learnable = reply.learnable,
                            isPlaceholder = false,
                            streaming = false
                        )
                    } else msg
                }
            } else {
                messages + ChatMessage(
                    text = shaped.shortText,
                    isUser = false,
                    fullText = shaped.fullText,
                    sources = replySources,
                    suggestions = nameSuggestions,
                    sourceQuestion = question,
                    learnable = reply.learnable
                )
            }
            isThinking = false
        }
    }

    fun expandMessage(messageId: Long) {
        messages = messages.map { msg ->
            val full = msg.fullText
            if (msg.id == messageId && full != null) msg.copy(text = full, expanded = true) else msg
        }
    }

    fun followQuestionFor(original: String, herbName: String): String {
        val fields = HerbAssistant.intentFields(original)
        return when {
            "الاستخدام" in fields -> "كيف أستخدم $herbName؟"
            "التحذيرات" in fields || "الأضرار" in fields -> "ما تحذيرات وأضرار $herbName؟"
            else -> "ما فوائد $herbName؟"
        }
    }

    fun rateMessage(messageId: Long, helpful: Boolean) {
        val target = messages.firstOrNull { it.id == messageId } ?: return
        scope.launch {

            val updated = withContext(Dispatchers.Default) {
                HerbAssistant.recordFeedback(target.sourceQuestion, target.text, helpful)
            }
            onAutoLearnedExamplesChange(updated)
            onFeedbackRecorded(target.sourceQuestion, target.text, helpful)
            messages = messages.map { if (it.id == messageId) it.copy(feedback = helpful) else it }
        }
    }

    LaunchedEffect(messages.size, isThinking) {
        val lastIndex = messages.size - 1 + if (isThinking) 1 else 0
        if (lastIndex >= 0) chatListState.animateScrollToItem(lastIndex)
    }

    Box(Modifier.fillMaxSize()) {
    SemoBackdrop(thinking = isThinking)
    Scaffold(
        containerColor = Color.Transparent,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            GlassTopBar(title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    SemoOrb(diameter = 36.dp, thinking = isThinking)
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(tr("سيمو المساعد"), fontWeight = FontWeight.SemiBold)
                        AnimatedContent(
                            targetState = isThinking,
                            transitionSpec = {
                                (fadeIn(tween(220)) + slideInVertically { it / 2 }) togetherWith
                                    (fadeOut(tween(140)) + slideOutVertically { -it / 2 })
                            },
                            label = "semoSubtitle"
                        ) { busy ->
                            Text(
                                if (busy) tr("يفكّر ويبحث في الموسوعة…") else tr("جاهز لمساعدتك"),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (busy) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }, navigationIcon = {
                GlassIconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, tr("رجوع")) }
            }, actions = {
                if (messages.isNotEmpty()) {
                    GlassIconButton(onClick = {
                        val shareText = buildChatShareText(messages)
                        val sendIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, "محادثة مع سيمو المساعد")
                            putExtra(Intent.EXTRA_TEXT, shareText)
                        }
                        context.startActivity(Intent.createChooser(sendIntent, "مشاركة المحادثة"))
                    }) { Icon(Icons.Filled.IosShare, tr("مشاركة المحادثة")) }
                }
                TextButton(onClick = { showAttachPicker = true }) {
                    Icon(Icons.Filled.Eco, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(if (attached.isEmpty()) tr("إرفاق") else "${attached.size}")
                }
            })
        }
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
                .imePadding()
        ) {

            AnimatedVisibility(visible = attached.isNotEmpty()) {
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(attached, key = { it.id }) { herb ->
                        InputChip(
                            selected = true,
                            onClick = { attachedIds = attachedIds - herb.id },
                            label = { Text(herb.name) },
                            trailingIcon = { Icon(Icons.Filled.Close, null, modifier = Modifier.size(16.dp)) }
                        )
                    }
                }
            }

            AnimatedVisibility(visible = attached.isEmpty() && focusHerbs.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AssistChip(
                        onClick = { focusHerbs = emptyList() },
                        label = { Text(tr("🧠 يتابع الحديث عن: ${focusHerbs.joinToString(" و") { it.name }}")) },
                        trailingIcon = { Icon(Icons.Filled.Close, null, modifier = Modifier.size(14.dp)) }
                    )
                }
            }

            val herbById = remember(herbs) { herbs.associateBy { it.id } }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (messages.isEmpty() && !isThinking) {
                    WelcomeState(
                        attached = attached,
                        allHerbs = herbs,
                        onSuggestionClick = { sendMessage(it) }
                    )
                } else {
                    LazyColumn(
                        state = chatListState,
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(messages, key = { it.id }) { message ->
                            ChatBubble(
                                message,
                                modifier = Modifier.animateItem(),
                                onRate = { helpful -> rateMessage(message.id, helpful) },
                                onExpand = { expandMessage(message.id) },
                                onOpenHerb = onOpenHerb,
                                onSuggestion = { name -> sendMessage(followQuestionFor(message.sourceQuestion, name)) },
                                herbById = herbById
                            )
                        }
                        if (isThinking) {
                            item(key = "typing") { TypingBubble(modifier = Modifier.animateItem()) }
                        }
                    }

                    val totalItems by remember { derivedStateOf { chatListState.layoutInfo.totalItemsCount } }
                    val lastVisibleIndex by remember {
                        derivedStateOf { chatListState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1 }
                    }
                    val showScrollToBottom = totalItems > 0 && lastVisibleIndex < totalItems - 1

                    androidx.compose.animation.AnimatedVisibility(
                        visible = showScrollToBottom,
                        modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp),
                        enter = androidx.compose.animation.fadeIn() + androidx.compose.animation.slideInVertically { it / 2 },
                        exit = androidx.compose.animation.fadeOut() + androidx.compose.animation.slideOutVertically { it / 2 }
                    ) {
                        SmallFloatingActionButton(
                            onClick = {
                                scope.launch {
                                    val target = messages.size - 1 + if (isThinking) 1 else 0
                                    if (target >= 0) chatListState.animateScrollToItem(target)
                                }
                            },
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
                        ) {
                            Icon(Icons.Filled.KeyboardArrowDown, contentDescription = tr("النزول لآخر رسالة"))
                        }
                    }
                }
            }

            if (!isThinking && inputText.isBlank()) {
                QuickQuestionRow(onPick = { sendMessage(it) })
            }
            SemoInputBar(
                value = inputText,
                onValueChange = { inputText = it },
                placeholder = if (attached.isEmpty()) tr("اسأل سيمو عن أي عشبة...") else tr("اسأل عن ${attached.joinToString(" أو ") { it.name }}..."),
                canSend = inputText.isNotBlank() && !isThinking,
                thinking = isThinking,
                onSend = { sendMessage(inputText) }
            )
        }
    }
    }

    if (showAttachPicker) {
        AttachHerbsDialog(
            herbs = herbs,
            initiallySelected = attachedIds.toSet(),
            onDismiss = { showAttachPicker = false },
            onConfirm = { ids ->
                attachedIds = ids.toList()
                showAttachPicker = false
            }
        )
    }
}

@Composable
private fun WelcomeState(attached: List<Herb>, allHerbs: List<Herb>, onSuggestionClick: (String) -> Unit) {
    val smooth = rememberSmoothMotionAllowed()
    val bobState: State<Float>? = if (smooth) {
        val t = rememberInfiniteTransition(label = "welcomeBob")
        t.animateFloat(
            initialValue = -1f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(2600, easing = AppMotion.Smooth), RepeatMode.Reverse),
            label = "welcomeBobValue"
        )
    } else null
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        RevealIn(delayMs = 0) {
            SemoOrb(
                diameter = 132.dp,
                modifier = Modifier.graphicsLayer { translationY = (bobState?.value ?: 0f) * 6.dp.toPx() }
            )
        }
        Spacer(Modifier.height(12.dp))
        RevealIn(delayMs = 180) {
            Text(tr("أهلاً، أنا سيمو 👋"), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(6.dp))
        RevealIn(delayMs = 300) {
            Text(
                tr("اسألني عن أي عشبة في الموسوعة، أو اطلب مقارنة بين أكثر من عشبة مباشرة داخل سؤالك — بلا اتصال إنترنت وبلا أي حظر على الإجابة."),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
        }
        Spacer(Modifier.height(22.dp))
        val suggestions = remember(attached, allHerbs) { HerbAssistant.quickSuggestions(attached, allHerbs) }
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            suggestions.forEachIndexed { index, suggestion ->
                RevealIn(delayMs = 460 + index * 110) {
                    SuggestionCard(suggestion) { onSuggestionClick(suggestion) }
                }
            }
        }
    }
}

@Composable
private fun SuggestionCard(text: String, onClick: () -> Unit) {
    val primary = MaterialTheme.colorScheme.primary
    val tertiary = MaterialTheme.colorScheme.tertiary
    val source = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val pressScale by com.salman.herbalencyclopedia.ui.theme.rememberPressScale(source, 0.96f)
    Card(
        onClick = onClick,
        interactionSource = source,
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            },
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.85f)),
        border = BorderStroke(1.dp, Brush.linearGradient(listOf(primary.copy(alpha = 0.4f), Color.Transparent, tertiary.copy(alpha = 0.25f))))
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(Brush.linearGradient(listOf(primary, tertiary))),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Filled.AutoAwesome, null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.width(12.dp))
            Text(tr(text), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun AttachHerbsDialog(
    herbs: List<Herb>,
    initiallySelected: Set<String>,
    onDismiss: () -> Unit,
    onConfirm: (Set<String>) -> Unit
) {
    var selected by remember { mutableStateOf(initiallySelected) }
    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            Column(Modifier.padding(20.dp)) {
                Text(tr("إرفاق أعشاب (اختياري)"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    tr("يفيد إرفاق عشبة أو أكثر (حتى $MAX_ATTACHED) في تضييق إجابات سيمو، ويمكّنك من طلب مقارنة صريحة بينها. ليس شرطاً لبدء الدردشة."),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp, bottom = 12.dp)
                )
                LazyColumn(Modifier.heightIn(max = 320.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(herbs, key = { it.id }) { herb ->
                        val isSelected = herb.id in selected
                        FilterChip(
                            selected = isSelected,
                            onClick = {
                                selected = when {
                                    isSelected -> selected - herb.id
                                    selected.size < MAX_ATTACHED -> selected + herb.id
                                    else -> selected
                                }
                            },
                            label = { Text(herb.name) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = { selected = emptySet() }) { Text(tr("مسح الكل")) }
                    Spacer(Modifier.width(4.dp))
                    TextButton(onClick = onDismiss) { Text(tr("إلغاء")) }
                    Spacer(Modifier.width(4.dp))
                    Button(onClick = { onConfirm(selected) }) { Text(tr("تم")) }
                }
            }
        }
    }
}

@Composable
private fun ChatBubble(
    message: ChatMessage,
    modifier: Modifier = Modifier,
    onRate: (Boolean) -> Unit = {},
    onExpand: () -> Unit = {},
    onOpenHerb: (String) -> Unit = {},
    onSuggestion: (String) -> Unit = {},
    herbById: Map<String, Herb> = emptyMap()
) {
    val primary = MaterialTheme.colorScheme.primary
    val tertiary = MaterialTheme.colorScheme.tertiary
    val translatedMsg = if (message.isUser) null else com.salman.herbalencyclopedia.ui.util.trDataDetailed(message.text)
    var showOriginalText by remember(message.id) { mutableStateOf(false) }
    val display = when {
        translatedMsg == null -> message.text
        showOriginalText -> translatedMsg.original
        else -> translatedMsg.text
    }
    val canReveal = !message.isUser && !message.isPlaceholder && !message.streaming && !message.streamed
    val shown = rememberRevealedLength(message.id, display.length, canReveal)
    val visibleText = if (shown >= display.length) display else display.take(shown)
    val typing = !message.isUser && !message.isPlaceholder && (message.streaming || visibleText.length < display.length)
    val caretAlpha = if (typing) {
        val t = rememberInfiniteTransition(label = "caret")
        val a by t.animateFloat(
            initialValue = 0.15f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(450), RepeatMode.Reverse),
            label = "caretAlpha"
        )
        a
    } else 0f
    val annotated = buildAnnotatedString {
        append(visibleText)
        if (typing) {
            withStyle(SpanStyle(color = primary.copy(alpha = caretAlpha))) { append(" ▍") }
        }
    }
    val bubbleShape = if (message.isUser) {
        RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomEnd = 6.dp, bottomStart = 20.dp)
    } else {
        RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp, bottomEnd = 26.dp, bottomStart = 6.dp)
    }

    Column(
        modifier.bubbleEntrance(message.id, message.isUser).fillMaxWidth(),
        horizontalAlignment = if (message.isUser) Alignment.End else Alignment.Start
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = if (message.isUser) Arrangement.End else Arrangement.Start
        ) {
            if (!message.isUser) {
                SemoOrb(diameter = 30.dp, animated = false)
                Spacer(Modifier.width(8.dp))
            }
            if (message.isUser) {
                Box(
                    Modifier
                        .widthIn(max = 300.dp)
                        .clip(bubbleShape)
                        .background(com.salman.herbalencyclopedia.ui.theme.LocalAppColors.current.simoBrush)
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Text(display, color = com.salman.herbalencyclopedia.ui.theme.OnImage, style = MaterialTheme.typography.bodyMedium)
                }
            } else {
                Surface(
                    shape = bubbleShape,
                    color = com.salman.herbalencyclopedia.ui.theme.LocalAppColors.current.cardHigh.copy(alpha = 0.94f),
                    border = BorderStroke(
                        1.dp,
                        Brush.linearGradient(listOf(com.salman.herbalencyclopedia.ui.theme.LocalAppColors.current.cardBorder, com.salman.herbalencyclopedia.ui.theme.LocalAppColors.current.cardBorder))
                    ),
                    modifier = Modifier.widthIn(max = 300.dp).animateContentSize(tween(220))
                ) {
                    if (message.isPlaceholder) {
                        Row(
                            Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            ShimmerText(display, Modifier.weight(1f, fill = false), MaterialTheme.typography.bodyMedium)
                            WaveDots()
                        }
                    } else {
                        Text(
                            annotated,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            color = MaterialTheme.colorScheme.onSurface,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }
        }
        if (translatedMsg != null && translatedMsg.isMachine && !message.isPlaceholder && !message.streaming) {
            androidx.compose.material3.TextButton(
                onClick = { showOriginalText = !showOriginalText },
                modifier = Modifier.padding(start = 30.dp)
            ) {
                Text(
                    if (showOriginalText) "Original Arabic · tap for translation"
                    else "Machine translation, not medically reviewed · tap for original",
                    style = MaterialTheme.typography.labelSmall
                )
            }
        }
        if (!message.isUser && !message.isPlaceholder && !message.streaming) {
            val clipboardManager = LocalClipboardManager.current
            val copyContext = LocalContext.current
            val copiedToastText = tr("تم نسخ الرد")
            var copied by remember { mutableStateOf(false) }
            LaunchedEffect(copied) {
                if (copied) {
                    delay(1600)
                    copied = false
                }
            }
            Row(
                Modifier.padding(start = 38.dp, top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                GlassIconButton(
                    onClick = {
                        clipboardManager.setText(AnnotatedString(message.text))
                        copied = true
                        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.TIRAMISU) {
                            android.widget.Toast.makeText(copyContext, copiedToastText, android.widget.Toast.LENGTH_SHORT).show()
                        }
                    },
                    size = 28.dp
                ) {
                    AnimatedContent(
                        targetState = copied,
                        transitionSpec = {
                            (scaleIn(tween(200)) + fadeIn(tween(200))) togetherWith (scaleOut(tween(120)) + fadeOut(tween(120)))
                        },
                        label = "copyIcon"
                    ) { done ->
                        if (done) {
                            Icon(Icons.Filled.Check, tr("تم نسخ الرد"), tint = primary, modifier = Modifier.size(15.dp))
                        } else {
                            Icon(Icons.Filled.ContentCopy, tr("نسخ الرد"), modifier = Modifier.size(15.dp))
                        }
                    }
                }
                if (message.learnable) {
                    when (message.feedback) {
                        null -> {
                            Text(
                                tr("هل كانت هذه الإجابة مفيدة؟"),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            GlassIconButton(onClick = { onRate(true) }, size = 28.dp) {
                                Icon(Icons.Filled.ThumbUp, tr("مفيدة"), modifier = Modifier.size(15.dp))
                            }
                            GlassIconButton(onClick = { onRate(false) }, size = 28.dp) {
                                Icon(Icons.Filled.ThumbDown, tr("غير مفيدة"), modifier = Modifier.size(15.dp))
                            }
                        }
                        true -> AppearOnce {
                            Text(
                                tr("🌱 شكراً، سُجّل تقييمك. تُعتمد الإجابة بعد تأكيدها من ٣ أجهزة مختلفة."),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        false -> AppearOnce {
                            Text(
                                tr("تم، لن يعتمد سيمو على هذه الإجابة تحديداً مرة أخرى."),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
        if (!message.isUser && !message.isPlaceholder && !message.streaming) {
            if (message.fullText != null && !message.expanded) {
                TextButton(onClick = onExpand, modifier = Modifier.padding(start = 34.dp)) {
                    Text(tr("اشرح أكثر"), style = MaterialTheme.typography.labelMedium)
                }
            }
            if (message.sources.isNotEmpty()) {
                AppearOnce {
                    Column {
                        Text(
                            tr("المصدر من الموسوعة:"),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 38.dp, top = 4.dp)
                        )
                        LazyRow(
                            contentPadding = PaddingValues(start = 38.dp, end = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(message.sources) { source ->
                                val sectionLabel = tr(SemoReplyPolicy.sourceLabel(source.field))
                                MiniHerbCard(
                                    name = source.herbName,
                                    section = sectionLabel,
                                    imageUrl = herbById[source.herbId]?.imageUrl,
                                    onClick = { onOpenHerb(source.herbId) }
                                )
                            }
                        }
                    }
                }
            }
            if (message.suggestions.isNotEmpty()) {
                AppearOnce {
                    Column {
                        Text(
                            tr("هل تقصد:"),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 38.dp, top = 4.dp)
                        )
                        LazyRow(
                            contentPadding = PaddingValues(start = 38.dp, end = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(message.suggestions) { name ->
                                AssistChip(
                                    onClick = { onSuggestion(name) },
                                    label = { Text(name, style = MaterialTheme.typography.labelSmall) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TypingBubble(modifier: Modifier = Modifier) {
    val primary = MaterialTheme.colorScheme.primary
    val tertiary = MaterialTheme.colorScheme.tertiary
    Row(
        modifier.bubbleEntrance("typing", false).fillMaxWidth(),
        horizontalArrangement = Arrangement.Start,
        verticalAlignment = Alignment.CenterVertically
    ) {
        SemoOrb(diameter = 34.dp, thinking = true)
        Spacer(Modifier.width(8.dp))
        Surface(
            shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = 4.dp, bottomEnd = 18.dp),
            color = com.salman.herbalencyclopedia.ui.theme.LocalAppColors.current.cardHigh.copy(alpha = 0.94f),
            border = BorderStroke(
                1.dp,
                Brush.linearGradient(listOf(com.salman.herbalencyclopedia.ui.theme.LocalAppColors.current.cardBorder, com.salman.herbalencyclopedia.ui.theme.LocalAppColors.current.cardBorder))
            )
        ) {
            Box(Modifier.padding(horizontal = 18.dp, vertical = 16.dp)) { WaveDots() }
        }
    }
}

@Composable
internal fun AssistantAvatar(size: androidx.compose.ui.unit.Dp) {
    SemoOrb(diameter = size, animated = size >= 64.dp)
}

private fun buildChatShareText(messages: List<ChatMessage>): String = buildString {
    appendLine("محادثة مع سيمو المساعد")
    appendLine()

    messages.filterNot { it.isPlaceholder }.forEach { m ->
        appendLine(if (m.isUser) "أنت: ${m.text}" else "سيمو: ${m.text}")
        appendLine()
    }
}

private val quickQuestions = listOf(
    "ما الأعشاب المهدئة؟",
    "أعشاب مفيدة للمعدة",
    "أعشاب آمنة للأطفال؟",
    "أعشاب تقوّي المناعة",
    "ما فوائد النعناع؟"
)

@Composable
private fun QuickQuestionRow(onPick: (String) -> Unit) {
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(bottom = 6.dp)
    ) {
        items(quickQuestions) { q ->
            com.salman.herbalencyclopedia.ui.components.AppChip(
                label = tr(q),
                icon = Icons.Filled.AutoAwesome,
                tint = com.salman.herbalencyclopedia.ui.theme.LocalAppColors.current.simoStart,
                onClick = { onPick(q) }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MiniHerbCard(name: String, section: String, imageUrl: String?, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = com.salman.herbalencyclopedia.ui.theme.LocalAppColors.current.cardHigh,
        border = BorderStroke(1.dp, com.salman.herbalencyclopedia.ui.theme.LocalAppColors.current.cardBorder)
    ) {
        Row(
            Modifier.padding(6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            com.salman.herbalencyclopedia.ui.components.HerbThumbnail(imageUrl = imageUrl, size = 40.dp)
            Column(Modifier.padding(end = 8.dp)) {
                Text(name, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, maxLines = 1)
                Text(section, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
        }
    }
}
