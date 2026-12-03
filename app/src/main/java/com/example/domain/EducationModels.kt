package com.example.domain

enum class EducationBoard(val displayName: String, val shortLabel: String) {
    CBSE("CBSE Board", "CBSE"),
    UP("UP Board", "UP Board"),
    ICSE("ICSE Board", "ICSE")
}

enum class StudyMedium(val displayName: String, val shortLabel: String, val speechLocale: String) {
    BILINGUAL("Hindi & English", "Hin + Eng", "en-IN"),
    ENGLISH("English Medium", "English", "en-IN"),
    HINDI("Hindi Medium", "हिन्दी", "hi-IN")
}

enum class AnswerDetailMode(val displayName: String, val description: String) {
    DETAILED("Detailed & Step-by-Step", "Clear explanations, formulas, and examples"),
    CONCISE("Short & Crisp", "Quick revision points and direct answers"),
    EXAM_PREP("Exam & Homework Mode", "Board-style objective & subjective answers")
}

enum class SubjectOption(val displayName: String, val hindiName: String) {
    GENERAL("All / General Knowledge", "सामान्य ज्ञान / सभी विषय"),
    MATHEMATICS("Mathematics", "गणित"),
    SCIENCE("Science", "विज्ञान"),
    PHYSICS("Physics", "भौतिक विज्ञान"),
    CHEMISTRY("Chemistry", "रसायन विज्ञान"),
    BIOLOGY("Biology", "जीव विज्ञान"),
    ENGLISH("English", "अंग्रेज़ी"),
    HINDI("Hindi", "हिन्दी"),
    SOCIAL_SCIENCE("Social Science", "सामाजिक विज्ञान"),
    HISTORY("History", "इतिहास"),
    GEOGRAPHY("Geography", "भूगोल"),
    CIVICS("Civics", "नागरिक शास्त्र"),
    COMPUTER_SCIENCE("Computer Science", "कंप्यूटर विज्ञान")
}

enum class ThemePreference(val displayName: String) {
    SYSTEM("System Default"),
    LIGHT("Light Mode"),
    DARK("Dark Mode")
}

enum class WebSearchMode(val displayName: String) {
    AUTO("Auto Search"),
    ALWAYS("Always Search Web"),
    OFF("Offline / AI Only")
}

data class StudyProfile(
    val classLevel: Int = 10,
    val board: EducationBoard = EducationBoard.CBSE,
    val medium: StudyMedium = StudyMedium.BILINGUAL,
    val subject: SubjectOption = SubjectOption.GENERAL,
    val answerMode: AnswerDetailMode = AnswerDetailMode.DETAILED
)

data class WebSource(
    val title: String,
    val url: String,
    val snippet: String,
    val sourceName: String
)

sealed interface WebSearchOutcome {
    data class Success(val sources: List<WebSource>) : WebSearchOutcome
    data class Unavailable(val reason: String) : WebSearchOutcome
    data object Skipped : WebSearchOutcome
}

data class QuickPromptSuggestion(
    val title: String,
    val subtitle: String,
    val prompt: String,
    val subject: SubjectOption
)

object EducationPresets {
    val classRange: List<Int> = (1..12).toList()

    val quickSuggestions = listOf(
        QuickPromptSuggestion(
            title = "Step-by-Step Maths",
            subtitle = "Solve quadratic equations with formula",
            prompt = "Solve x² - 5x + 6 = 0 step by step using the quadratic formula, and explain the discriminant.",
            subject = SubjectOption.MATHEMATICS
        ),
        QuickPromptSuggestion(
            title = "सरल भाषा में विज्ञान (Hindi)",
            subtitle = "प्रकाश संश्लेषण (Photosynthesis) समझाएं",
            prompt = "प्रकाश संश्लेषण (Photosynthesis) क्या है? समीकरण, उदाहरण और परीक्षा के लिए मुख्य बिंदु सरल हिन्दी में बताएं।",
            subject = SubjectOption.SCIENCE
        ),
        QuickPromptSuggestion(
            title = "Board Exam Prep",
            subtitle = "Newton's Laws + Formulas & MCQs",
            prompt = "Explain Newton's three laws of motion with formulas, real-life examples, 2 objective MCQs, and 1 subjective exam question.",
            subject = SubjectOption.PHYSICS
        ),
        QuickPromptSuggestion(
            title = "Current GK & Web Search",
            subtitle = "Latest ISRO space missions with sources",
            prompt = "What are India's latest ISRO space missions and achievements? Give key facts with reliable sources.",
            subject = SubjectOption.GENERAL
        )
    )
}
