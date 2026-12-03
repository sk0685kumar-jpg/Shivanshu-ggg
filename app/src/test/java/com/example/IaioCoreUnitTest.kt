package com.example

import com.example.data.ai.CREATOR_EXACT_ANSWER
import com.example.data.ai.IaioAiRepository
import com.example.domain.EducationBoard
import com.example.domain.EducationPresets
import com.example.domain.StudyMedium
import com.example.domain.SubjectOption
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IaioCoreUnitTest {

    @Test
    fun `creator identity detector matches direct creator questions only`() {
        val ai = IaioAiRepository()
        assertTrue(ai.isCreatorIdentityQuestion("Who created you?"))
        assertTrue(ai.isCreatorIdentityQuestion("Who is your developer?"))
        assertTrue(ai.isCreatorIdentityQuestion("Who made IAIO?"))
        assertTrue(ai.isCreatorIdentityQuestion("तुम्हें किसने बनाया?"))
        assertFalse(ai.isCreatorIdentityQuestion("Who created the Indian Constitution?"))
        assertEquals(
            "मुझे SHIVANSHU ने बनाया है। मेरा नाम IAIO है और मेरा पूरा नाम Indian AI Organisation है।",
            CREATOR_EXACT_ANSWER
        )
    }

    @Test
    fun `education system covers class 1 to 12 boards mediums and subjects`() {
        assertEquals((1..12).toList(), EducationPresets.classRange)
        assertTrue(EducationBoard.entries.containsAll(listOf(EducationBoard.CBSE, EducationBoard.UP, EducationBoard.ICSE)))
        assertTrue(StudyMedium.entries.containsAll(listOf(StudyMedium.HINDI, StudyMedium.ENGLISH)))
        assertTrue(SubjectOption.entries.contains(SubjectOption.MATHEMATICS))
        assertTrue(SubjectOption.entries.contains(SubjectOption.PHYSICS))
        assertTrue(SubjectOption.entries.contains(SubjectOption.CHEMISTRY))
        assertTrue(SubjectOption.entries.contains(SubjectOption.BIOLOGY))
        assertTrue(SubjectOption.entries.contains(SubjectOption.COMPUTER_SCIENCE))
        assertTrue(SubjectOption.entries.contains(SubjectOption.HISTORY))
        assertTrue(SubjectOption.entries.contains(SubjectOption.GEOGRAPHY))
        assertTrue(SubjectOption.entries.contains(SubjectOption.CIVICS))
    }
}
