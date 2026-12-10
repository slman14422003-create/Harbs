package com.salman.herbalencyclopedia.data.repository

import android.content.Context
import com.salman.herbalencyclopedia.data.translate.TranslationRepository

class AppContainer(context: Context) {

    val appContext: Context = context.applicationContext
    val herbRepository: HerbRepository by lazy { HerbRepository() }
    val authRepository: AuthRepository by lazy { AuthRepository(context.applicationContext) }
    val preferencesRepository: PreferencesRepository by lazy {
        PreferencesRepository(context.applicationContext)
    }
    val herbStatsRepository: HerbStatsRepository by lazy { HerbStatsRepository() }
    val feedbackRepository: FeedbackRepository by lazy { FeedbackRepository() }

    val deviceStatsRepository: DeviceStatsRepository by lazy { DeviceStatsRepository() }

    val crashLogRepository: CrashLogRepository by lazy { CrashLogRepository() }

    val maintenanceRepository: MaintenanceRepository by lazy { MaintenanceRepository() }

    val semoLearningRepository: SemoLearningRepository by lazy { SemoLearningRepository() }

    val semoTrainedRepository: SemoTrainedRepository by lazy { SemoTrainedRepository() }

    val semoWebHerbRepository: SemoWebHerbRepository by lazy { SemoWebHerbRepository() }

    val translationRepository: TranslationRepository by lazy {
        TranslationRepository.shared(context.applicationContext)
    }
}

