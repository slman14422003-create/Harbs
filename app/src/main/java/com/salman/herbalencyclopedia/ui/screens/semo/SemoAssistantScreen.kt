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
import com.salman.herbalencyclopedia.data.ai.AiConfig
import com.salman.herbalencyclopedia.data.ai.HerbAssistant
import com.salman.herbalencyclopedia.data.ai.OnlineAssistant
import com.salman.herbalencyclopedia.data.ai.SemoPipeline
import com.salman.herbalencyclopedia.data.ai.SemoReplyPolicy
import com.salman.herbalencyclopedia.data.ai.TrainedExample
import com.salman.herbalencyclopedia.data.ai.WebGather
import com.salman.herbalencyclopedia.data.ai.local.LocalLlmManager
import com.salman.herbalencyclopedia.data.ai.local.LocalRephraser
import com.salman.herbalencyclopedia.data.ai.local.RephraseValidator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import com.salman.herbalencyclopedia.data.search.Grounding
import com.salman.herbalencyclopedia.data.search.GroundedPoint
import com.salman.herbalencyclopedia.data.search.HybridSearch
import com.salman.herbalencyclopedia.data.search.NameSuggester
import com.salman.herbalencyclopedia.data.search.SearchTuning
import com.salman.herbalencyclopedia.data.search.SourceRef
import com.salman.herbalencyclopedia.ui.theme.LocalPerformanceMode
import com.salman.herbalencyclopedia.data.ai.hasActiveInternetConnection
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

/**
 * عبارات "سيمو يفكّر" المعروضة كفقاعة حقيقية (لا مجرد نقاط متحرّكة) قبل
 * البحث الفعلي في الموسوعة — انظر [HerbAssistant.needsThinking] وsendMessage
 * أدناه. عشوائية الاختيار حتى لا تتكرر نفس الجملة بالضبط في كل مرة.
 */
private val thinkingPhrasePool = listOf(
    "أممم، حسناً، دعني أفكر وأبحث في الموسوعة 🌿",
    "لحظة، سأبحث في بيانات الموسوعة عن أفضل إجابة لك 🔎",
    "حسناً، دعني أراجع كل ما لدي عن هذا في الموسوعة 🌿",
    "طيب، سأبحث بعمق في الموسوعة قبل أن أجيبك 🔎"
)

/**
 * [learnable] = هل هذا الرد ناتج عن بحث حر فعلي (وليس ترحيباً/شكراً/حالة
 * مدرَّبة مسبقاً)؟ في هذه الحالة فقط تُعرض أزرار تقييم 👍/👎 تحت الفقاعة،
 * وتقييم المستخدم هو ما يغذّي "تعلّم سيمو الذاتي" (انظر [HerbAssistant.recordFeedback]).
 * [feedback] = null قبل أي تقييم، true بعد 👍، false بعد 👎 (لإخفاء الأزرار
 * واستبدالها برسالة تأكيد قصيرة بعد أول تقييم).
 */
private data class ChatMessage(
    val text: String,
    val isUser: Boolean,
    val sourceQuestion: String = "",
    val learnable: Boolean = false,
    val feedback: Boolean? = null,
    // ── فقاعة "أفكّر وأبحث" المؤقتة (انظر sendMessage): تُعرض فور استلام
    // سؤال يحتاج بحثاً فعلياً ([HerbAssistant.needsThinking])، بنفس مُعرِّف
    // [id] الذي يُستبدَل محتواه لاحقاً بالإجابة الحقيقية بمجرد جهوزها —
    // بدل إضافة فقاعة جديدة منفصلة، فيبدو الأمر كأن سيمو "أكمل تفكيره" في
    // نفس الفقاعة لا أنه أرسل رسالتين. ──
    val isPlaceholder: Boolean = false,
    val sources: List<SourceRef> = emptyList(),
    val fullText: String? = null,
    val expanded: Boolean = false,
    val suggestions: List<String> = emptyList(),
    val streaming: Boolean = false,
    val streamed: Boolean = false,
    val id: Long = System.nanoTime()
)

/**
 * سيمو — واجهة دردشة ذكاء اصطناعي كاملة الشاشة، وليست "شاشة مقارنة".
 * الدردشة هي الواجهة الأساسية دائماً: يمكن سؤال سيمو عن أي عشبة موجودة في
 * الموسوعة مباشرة بذكر اسمها في السؤال، دون أي حاجة لاختيار شيء مسبقاً.
 * إرفاق عشبة أو أكثر (اختياري تماماً، عبر زر "إرفاق" في الأعلى) يفيد فقط
 * في تضييق نطاق الإجابة على أعشاب بعينها؛ أما "المقارنة" المنظّمة بين أكثر
 * من عشبة فلا تحدث إطلاقاً إلا إذا طلبها المستخدم صراحة — إما بإرفاق
 * عشبتين أو أكثر، أو بذكر اسمَي عشبتين معاً في نص السؤال نفسه (مثل: "قارن
 * بين الزنجبيل والقرفة"). لا يوجد أي شرط لإضافة عشبتين لتفعيل الدردشة.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SemoAssistantScreen(
    herbs: List<Herb>,
    onBack: () -> Unit,
    // ── توسيع "صلاحيات" سيمو ليشمل كل الموسوعة: يمرَّر هنا حيّاً من
    // UiState.blends (نفس مصدر شاشة الخلطات)، فيدخل ضمن نطاق البحث الحر
    // العام تلقائياً — دون أي تأثير على منطق مقارنة الأعشاب المحدَّدة، الذي
    // يبقى كما هو تماماً. ──
    blends: List<Blend> = emptyList(),
    // ── تعلّم سيمو الذاتي: قائمة الحالات المتعلَّمة تُمرَّر حيّة من
    // DataStore عبر HerbalNavGraph، وأي تقييم 👍/👎 هنا يُحدّثها فوراً عبر
    // onAutoLearnedExamplesChange لتُحفظ وتُطبَّق في كل محادثة قادمة محلياً
    // على هذا الجهاز. ──
    onAutoLearnedExamplesChange: (List<TrainedExample>) -> Unit = {},
    // ── مزامنة التعلّم بين الأجهزة: يُستدعى بنفس لحظة التقييم (helpful=true
    // بعد 👍، false بعد 👎) بجانب onAutoLearnedExamplesChange أعلاه، منفصلاً
    // عمداً عنه — الحفظ المحلي عبر onAutoLearnedExamplesChange مضمون
    // ومستقل دوماً حتى بلا إنترنت، بينما هذا الاستدعاء يرفع نفس الحالة
    // (fire-and-forget) إلى مجموعة "semo_learned" المشتركة على Firestore
    // (انظر AppViewModel.contributeSemoLearning/demoteSemoLearning) كي
    // تستفيد منها بقية الأجهزة دون تعلّمها من الصفر. ──
    onFeedbackRecorded: (question: String, answer: String, helpful: Boolean) -> Unit = { _, _, _ -> },
    // ── معرفة الإنترنت: أعشاب/أسماء بديلة تعلّمها سيمو سابقاً (تُدمَج بالموسوعة محلياً)، وإشعارات
    // تعلّم عشبة جديدة أو سؤال بلا جواب (تُرفَع لـFirestore عبر AppViewModel). ──
    webHerbs: List<WebHerb> = emptyList(),
    onWebHerbLearned: (WebHerb) -> Unit = {},
    onUnanswered: (String) -> Unit = {},
    onOpenHerb: (String) -> Unit = {}
) {
    val allHerbs = remember(herbs, webHerbs) { herbs + webHerbs.mapNotNull { it.toHerb() } }
    var attachedIds by remember { mutableStateOf<List<String>>(emptyList()) }
    val attached = attachedIds.mapNotNull { id -> herbs.firstOrNull { it.id == id } }
    var showAttachPicker by remember { mutableStateOf(false) }

    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val smoothAllowed = rememberSmoothMotionAllowed()
    val ecoMode = !LocalPerformanceMode.current.isHighQuality

    DisposableEffect(Unit) {
        onDispose { LocalLlmManager.release() }
    }

    var messages by remember { mutableStateOf(listOf<ChatMessage>()) }
    var isThinking by remember { mutableStateOf(false) }
    var inputText by remember { mutableStateOf("") }
    val chatListState = androidx.compose.foundation.lazy.rememberLazyListState()

    // ── ذاكرة المحادثة: آخر عشبة/أعشاب كانت "محور تركيز" الحديث فعلياً
    // (سواء عبر إرفاق يدوي أو ذكر اسم صريح في السؤال). تُستخدم لاحقاً في
    // sendMessage عندما يسأل المستخدم سؤال متابعة واضح (انظر
    // [HerbAssistant.isFollowUpQuestion]) دون تكرار اسم العشبة، فيبقى سيمو
    // "متذكّراً" موضوع الحديث بدل السقوط في بحث عام بكل الموسوعة فقط لأن
    // الاسم لم يُكرَّر. تُصفَّر تلقائياً حين ينتقل الحديث فعلياً لسؤال عام
    // جديد لا علاقة له بالعشبة السابقة (انظر منطق التحديث في sendMessage).
    var focusHerbs by remember { mutableStateOf<List<Herb>>(emptyList()) }

    fun sendMessage(raw: String) {
        val question = raw.trim()
        if (question.isBlank() || isThinking) return
        val priorTurns = messages
            .filter { !it.isPlaceholder && it.text.isNotBlank() }
            .map { OnlineAssistant.ChatTurn(it.isUser, if (it.isUser) it.text else (it.fullText ?: it.text)) }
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
            delay((400L..750L).random())

            // ── "أفكّر قبل أن أجيب": بنفس شروط `if` الأولى التي يستخدمها
            // [HerbAssistant.answerDetailed] لتمييز الردود الفورية الجاهزة
            // (ترحيب/شكر/حالة مدرَّبة) عن الأسئلة التي تحتاج بحثاً فعلياً —
            // فقط النوع الثاني يستحق فقاعة "دعني أفكر وأبحث" قبل الإجابة،
            // تماماً كما يوضّح مساعد جيد خطته قبل تنفيذها بدل إجابة تظهر
            // فجأة بلا سياق.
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
            // ═══ المسار الجديد: الموسوعة أولاً، ثم الإنترنت لتعليم سيمو ═══
            // ١) كل جواب يُبنى أولاً محلياً من الموسوعة (مع أعشاب الإنترنت التي تعلّمها سيمو سابقاً).
            // ٢) فقط إن لم تُوجد العشبة محلياً (أو كان التطابق المحلي ضعيفاً) والاتصال متاح،
            //    يبحث Gemini في الإنترنت، فتُحفَظ العشبة في "semo_web_herbs" وتصير متاحة أوفلاين.
            // ٣) لا يُحفَظ أي جواب من Gemini كحالة مدرَّبة ذاتياً بعد الآن (كان يلوّث الموسوعة المشتركة).
            var lastPartialUiUpdate = 0L
            val result = SemoPipeline.run(
                SemoPipeline.Request(
                    question = question,
                    showThinkingBubble = showThinkingBubble,
                    attached = attached,
                    allHerbs = allHerbs,
                    blends = blends,
                    focusHerbs = focusHerbs,
                    priorTurns = priorTurns,
                    context = context,
                    ecoMode = ecoMode
                ),
                SemoPipeline.Hooks(
                    onPartial = { partial ->
                        val now = System.currentTimeMillis()
                        val placeholderId = thinkingMessageId
                        if (smoothAllowed && placeholderId != null && now - lastPartialUiUpdate >= 80L) {
                            lastPartialUiUpdate = now
                            messages = messages.map { msg ->
                                if (msg.id == placeholderId) msg.copy(text = partial, isPlaceholder = false, streaming = true, streamed = true) else msg
                            }
                        }
                    },
                    onLocalFailed = {
                        val placeholderId = thinkingMessageId
                        if (placeholderId != null) {
                            messages = messages.map { msg ->
                                if (msg.id == placeholderId) msg.copy(text = thinkingPhrasePool.random(), isPlaceholder = true, streaming = false) else msg
                            }
                        }
                    },
                    onWebHerbLearned = onWebHerbLearned,
                    onUnanswered = onUnanswered
                )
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
            // نفس السبب أعلاه: [HerbAssistant.recordFeedback] يعيد تحليل نص
            // السؤال والرد الحاليين لمطابقتهما مع الحالات المتعلَّمة سابقاً —
            // حساب أخف من [answerDetailed] لكنه يبقى تحليل نص، فيُفضَّل عدم
            // تنفيذه على خيط الواجهة كذلك.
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
            // شريط الأعشاب المرفقة: اختياري بالكامل، يظهر فقط عند وجود إرفاق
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

            // ── مؤشر "ذاكرة المحادثة": يظهر فقط حين لا يوجد إرفاق يدوي (ذاك
            // يظهر أصلاً في الشريط أعلاه) وتوجد فعلاً عشبة/أعشاب محفوظة من
            // سؤال سابق يستخدمها سيمو تلقائياً للمتابعة (انظر focusHerbs في
            // sendMessage) — حتى يفهم المستخدم لماذا أجاب سيمو عن عشبة لم
            // يذكرها في آخر سؤال، ويملك خياراً صريحاً لمسح هذا التركيز.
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
                                onSuggestion = { name -> sendMessage(followQuestionFor(message.sourceQuestion, name)) }
                            )
                        }
                        if (isThinking) {
                            item(key = "typing") { TypingBubble(modifier = Modifier.animateItem()) }
                        }
                    }

                    // زر "السكرول للأسفل" لم يكن موجوداً أصلاً: عند التمرير
                    // لأعلى لقراءة رسائل قديمة في محادثة طويلة، لا توجد أي
                    // وسيلة للعودة السريعة لآخر رسالة سوى السحب اليدوي حتى
                    // النهاية. يظهر الآن فقط عندما يكون آخر عنصر في القائمة
                    // غير ظاهر فعلياً على الشاشة (المستخدم مبتعد عن الأسفل)،
                    // ويختفي تلقائياً بمجرد الوصول لآخر رسالة — بدل زر ثابت
                    // دائم الظهور بلا فائدة حين تكون المحادثة قصيرة أصلاً.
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
    onSuggestion: (String) -> Unit = {}
) {
    val primary = MaterialTheme.colorScheme.primary
    val tertiary = MaterialTheme.colorScheme.tertiary
    val display = tr(message.text)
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
    val bubbleShape = RoundedCornerShape(
        topStart = 18.dp, topEnd = 18.dp,
        bottomStart = if (message.isUser) 18.dp else 4.dp,
        bottomEnd = if (message.isUser) 4.dp else 18.dp
    )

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
                        .background(Brush.linearGradient(listOf(primary, lerp(primary, tertiary, 0.55f))))
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Text(display, color = MaterialTheme.colorScheme.onPrimary, style = MaterialTheme.typography.bodyMedium)
                }
            } else {
                Surface(
                    shape = bubbleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.9f),
                    border = BorderStroke(
                        1.dp,
                        Brush.linearGradient(listOf(primary.copy(alpha = 0.5f), Color.Transparent, tertiary.copy(alpha = 0.3f)))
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
                                AssistChip(
                                    onClick = { onOpenHerb(source.herbId) },
                                    label = { Text(source.herbName + " · " + sectionLabel, style = MaterialTheme.typography.labelSmall) }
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
            color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.9f),
            border = BorderStroke(
                1.dp,
                Brush.linearGradient(listOf(primary.copy(alpha = 0.5f), Color.Transparent, tertiary.copy(alpha = 0.3f)))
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
    // نستبعد فقاعة "أفكّر وأبحث" المؤقتة إن كانت ما تزال معروضة لحظة
    // المشاركة (نادر) — نصّها انتقالي فقط ولا معنى لتضمينه في نسخة محفوظة
    // من المحادثة.
    messages.filterNot { it.isPlaceholder }.forEach { m ->
        appendLine(if (m.isUser) "أنت: ${m.text}" else "سيمو: ${m.text}")
        appendLine()
    }
}
