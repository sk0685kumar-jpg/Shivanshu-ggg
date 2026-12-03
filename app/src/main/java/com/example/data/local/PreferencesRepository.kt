package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.AnswerDetailMode
import com.example.domain.EducationBoard
import com.example.domain.StudyMedium
import com.example.domain.StudyProfile
import com.example.domain.SubjectOption
import com.example.domain.ThemePreference
import com.example.domain.WebSearchMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "shivam_prefs")

data class AppSettings(
    val themePreference: ThemePreference = ThemePreference.SYSTEM,
    val studyProfile: StudyProfile = StudyProfile(),
    val webSearchMode: WebSearchMode = WebSearchMode.AUTO,
    val voiceAutoSpeak: Boolean = false
)

class PreferencesRepository(private val context: Context) {
    private object Keys {
        val THEME = stringPreferencesKey("theme_preference")
        val CLASS_LEVEL = intPreferencesKey("class_level")
        val BOARD = stringPreferencesKey("education_board")
        val MEDIUM = stringPreferencesKey("study_medium")
        val SUBJECT = stringPreferencesKey("subject_option")
        val ANSWER_MODE = stringPreferencesKey("answer_detail_mode")
        val WEB_SEARCH_MODE = stringPreferencesKey("web_search_mode")
        val VOICE_AUTO_SPEAK = booleanPreferencesKey("voice_auto_speak")
    }

    val settingsFlow: Flow<AppSettings> = context.dataStore.data.map { prefs ->
        AppSettings(
            themePreference = prefs[Keys.THEME]?.let { name ->
                ThemePreference.entries.firstOrNull { it.name == name }
            } ?: ThemePreference.SYSTEM,
            studyProfile = StudyProfile(
                classLevel = (prefs[Keys.CLASS_LEVEL] ?: 10).coerceIn(1, 12),
                board = prefs[Keys.BOARD]?.let { name ->
                    EducationBoard.entries.firstOrNull { it.name == name }
                } ?: EducationBoard.CBSE,
                medium = prefs[Keys.MEDIUM]?.let { name ->
                    StudyMedium.entries.firstOrNull { it.name == name }
                } ?: StudyMedium.BILINGUAL,
                subject = prefs[Keys.SUBJECT]?.let { name ->
                    SubjectOption.entries.firstOrNull { it.name == name }
                } ?: SubjectOption.GENERAL,
                answerMode = prefs[Keys.ANSWER_MODE]?.let { name ->
                    AnswerDetailMode.entries.firstOrNull { it.name == name }
                } ?: AnswerDetailMode.DETAILED
            ),
            webSearchMode = prefs[Keys.WEB_SEARCH_MODE]?.let { name ->
                WebSearchMode.entries.firstOrNull { it.name == name }
            } ?: WebSearchMode.AUTO,
            voiceAutoSpeak = prefs[Keys.VOICE_AUTO_SPEAK] ?: false
        )
    }

    suspend fun setThemePreference(theme: ThemePreference) {
        context.dataStore.edit { it[Keys.THEME] = theme.name }
    }

    suspend fun updateStudyProfile(profile: StudyProfile) {
        context.dataStore.edit { prefs ->
            prefs[Keys.CLASS_LEVEL] = profile.classLevel.coerceIn(1, 12)
            prefs[Keys.BOARD] = profile.board.name
            prefs[Keys.MEDIUM] = profile.medium.name
            prefs[Keys.SUBJECT] = profile.subject.name
            prefs[Keys.ANSWER_MODE] = profile.answerMode.name
        }
    }

    suspend fun setWebSearchMode(mode: WebSearchMode) {
        context.dataStore.edit { it[Keys.WEB_SEARCH_MODE] = mode.name }
    }

    suspend fun setVoiceAutoSpeak(enabled: Boolean) {
        context.dataStore.edit { it[Keys.VOICE_AUTO_SPEAK] = enabled }
    }
}
