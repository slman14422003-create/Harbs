package com.salman.herbalencyclopedia.ui.theme

import android.content.Context

/**
 * قبل هذا الملف كان أول تشغيل للتطبيق يعطي كل جهاز (ضعيفاً كان أو قوياً)
 * وضع "أداء عالٍ" افتراضياً (انظر PerformanceMode.fromId)، وينتظر أن يذهب
 * المستخدم بنفسه للإعدادات ويبدّله يدوياً لوضع "اقتصادي" لو جهازه ضعيف —
 * وهذا عملياً لا يحدث لمعظم الناس، فتبقى الأجهزة الضعيفة تعاني تقطيعاً
 * من أول لحظة تشغيل.
 *
 * هذه الدالة تفحص قدرة الجهاز فعلياً (نفس الإشارة الرسمية التي يستخدمها
 * أندرويد نفسه لتحديد الأجهزة "منخفضة الإمكانيات" + إجمالي الرام) وتختار
 * وضعاً افتراضياً مناسباً تلقائياً — بينما يبقى بإمكان المستخدم تجاوز هذا
 * الاختيار يدوياً من الإعدادات في أي وقت (تفضيله المحفوظ له الأولوية دائماً،
 * هذه الدالة تُستخدم فقط كقيمة افتراضية أول مرة).
 */
fun recommendedPerformanceMode(context: Context): PerformanceMode {
    if (com.salman.herbalencyclopedia.data.ai.local.LocalLlmGate.isWeakDevice(context)) {
        return PerformanceMode.ECO
    }
    if (isBatterySaverOn(context)) return PerformanceMode.ECO
    return PerformanceMode.HIGH_QUALITY
}
