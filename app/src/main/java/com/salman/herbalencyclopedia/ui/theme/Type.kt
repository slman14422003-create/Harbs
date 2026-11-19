package com.salman.herbalencyclopedia.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.googlefonts.Font
import androidx.compose.ui.text.googlefonts.GoogleFont
import androidx.compose.ui.unit.sp
import com.salman.herbalencyclopedia.R

/**
 * خط "Tajawal" العربي عبر Google Fonts (Downloadable Fonts): يُحمَّل من
 * جهاز المستخدم وقت التشغيل عبر خدمات Google Play، فلا يحتاج ملف خط
 * داخل المشروع — لكنه يحتاج اتصال إنترنت أول مرة على جهاز المستخدم فقط
 * (يُخزَّن محلياً بعدها). Tajawal أنسب للطابع "الطبي/النباتي" الهادئ
 * للتطبيق من الخط الافتراضي. شهادات الموفّر في res/values/font_certs.xml.
 */
private val googleFontProvider = GoogleFont.Provider(
    providerAuthority = "com.google.android.gms.fonts",
    providerPackage = "com.google.android.gms",
    certificates = R.array.com_google_android_gms_fonts_certs
)

private val plexArabic = GoogleFont("IBM Plex Sans Arabic")
private val amiri = GoogleFont("Amiri")

/** خط النص الأساسي: IBM Plex Sans Arabic (يتراجع تلقائياً لخط النظام إن تعذّر التحميل). */
val BodyFontFamily = FontFamily(
    Font(googleFont = plexArabic, fontProvider = googleFontProvider, weight = FontWeight.Normal),
    Font(googleFont = plexArabic, fontProvider = googleFontProvider, weight = FontWeight.Medium),
    Font(googleFont = plexArabic, fontProvider = googleFontProvider, weight = FontWeight.SemiBold),
    Font(googleFont = plexArabic, fontProvider = googleFontProvider, weight = FontWeight.Bold)
)

/** الخط الخطّي (Amiri) للعناوين وأسماء الأعشاب فقط. */
val DisplayFontFamily = FontFamily(
    Font(googleFont = amiri, fontProvider = googleFontProvider, weight = FontWeight.Normal),
    Font(googleFont = amiri, fontProvider = googleFontProvider, weight = FontWeight.Bold)
)

@Deprecated("use BodyFontFamily")
val TajawalFontFamily = BodyFontFamily

/** اسم العشبة: كبير وعريض بخط Amiri. */
val HerbNameStyle = TextStyle(fontFamily = DisplayFontFamily, fontWeight = FontWeight.Bold, fontSize = 26.sp, lineHeight = 36.sp)

/** الاسم العلمي: أصغر، مائل، بلون خافت (يُلوَّن عند الاستخدام). */
val ScientificNameStyle = TextStyle(fontFamily = BodyFontFamily, fontStyle = FontStyle.Italic, fontWeight = FontWeight.Normal, fontSize = 13.sp, lineHeight = 18.sp)

val HerbalTypography = Typography(
    headlineLarge = TextStyle(fontFamily = DisplayFontFamily, fontWeight = FontWeight.Bold, fontSize = 32.sp, lineHeight = 42.sp),
    headlineMedium = TextStyle(fontFamily = DisplayFontFamily, fontWeight = FontWeight.Bold, fontSize = 26.sp, lineHeight = 36.sp),
    headlineSmall = TextStyle(fontFamily = DisplayFontFamily, fontWeight = FontWeight.Bold, fontSize = 22.sp, lineHeight = 32.sp),
    titleLarge = TextStyle(fontFamily = BodyFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 20.sp, lineHeight = 28.sp),
    titleMedium = TextStyle(fontFamily = BodyFontFamily, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 24.sp),
    titleSmall = TextStyle(fontFamily = BodyFontFamily, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 20.sp),
    bodyLarge = TextStyle(fontFamily = BodyFontFamily, fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 26.sp),
    bodyMedium = TextStyle(fontFamily = BodyFontFamily, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 22.sp),
    bodySmall = TextStyle(fontFamily = BodyFontFamily, fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 18.sp),
    labelLarge = TextStyle(fontFamily = BodyFontFamily, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 20.sp),
    labelMedium = TextStyle(fontFamily = BodyFontFamily, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp),
    labelSmall = TextStyle(fontFamily = BodyFontFamily, fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 16.sp)
)


/**
 * قبل هذا التعديل كان حجم النص يقدّم 3 مراحل فقط (عادي/كبير/أكبر) بحد
 * أقصى 1.30x — غير كافٍ لمن يحتاج تكبيراً أوضح لصعوبة في الرؤية. الآن 5
 * مراحل تدريجية تصل حتى 1.55x، بخطوات أصغر بين المراحل الأولى (لتغيير
 * لطيف قابل للملاحظة) وخطوات أوسع قرب النهاية (لمن يحتاج تكبيراً حقيقياً).
 */
val FontScaleFactors = listOf(1f, 1.12f, 1.24f, 1.38f, 1.55f)

fun Typography.scaled(level: Int): Typography {
    val factor = FontScaleFactors[level.coerceIn(0, FontScaleFactors.lastIndex)]
    fun TextStyle.s() = copy(fontSize = fontSize * factor, lineHeight = lineHeight * factor)
    return copy(headlineLarge=headlineLarge.s(), headlineMedium=headlineMedium.s(), headlineSmall=headlineSmall.s(), titleLarge=titleLarge.s(), titleMedium=titleMedium.s(), titleSmall=titleSmall.s(), bodyLarge=bodyLarge.s(), bodyMedium=bodyMedium.s(), bodySmall=bodySmall.s(), labelLarge=labelLarge.s(), labelMedium=labelMedium.s(), labelSmall=labelSmall.s())
}
