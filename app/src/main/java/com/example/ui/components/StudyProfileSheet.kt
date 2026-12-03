package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.domain.AnswerDetailMode
import com.example.domain.EducationBoard
import com.example.domain.EducationPresets
import com.example.domain.StudyMedium
import com.example.domain.StudyProfile
import com.example.domain.SubjectOption

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun StudyProfileSheet(
    currentProfile: StudyProfile,
    onSaveProfile: (StudyProfile) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var draft by remember(currentProfile) { mutableStateOf(currentProfile) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "Study Profile (Class 1 – 12)",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Tailor IAIO answers to your class, board syllabus, medium, and subject.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Class 1 to 12
            Text(
                text = "Class / Grade",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                EducationPresets.classRange.forEach { cls ->
                    FilterChip(
                        selected = draft.classLevel == cls,
                        onClick = { draft = draft.copy(classLevel = cls) },
                        label = { Text("Class $cls") },
                        modifier = Modifier.testTag("class_chip_$cls")
                    )
                }
            }

            // Board
            Text(
                text = "Education Board",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                EducationBoard.entries.forEach { board ->
                    FilterChip(
                        selected = draft.board == board,
                        onClick = { draft = draft.copy(board = board) },
                        label = { Text(board.displayName) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer
                        ),
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Medium
            Text(
                text = "Language Medium",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StudyMedium.entries.forEach { medium ->
                    FilterChip(
                        selected = draft.medium == medium,
                        onClick = { draft = draft.copy(medium = medium) },
                        label = { Text(medium.shortLabel) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Answer Detail Mode
            Text(
                text = "Answer Style",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                AnswerDetailMode.entries.forEach { mode ->
                    FilterChip(
                        selected = draft.answerMode == mode,
                        onClick = { draft = draft.copy(answerMode = mode) },
                        label = { Text(mode.displayName) }
                    )
                }
            }

            // Subjects
            Text(
                text = "Subject Focus",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                SubjectOption.entries.forEach { subject ->
                    FilterChip(
                        selected = draft.subject == subject,
                        onClick = { draft = draft.copy(subject = subject) },
                        label = { Text(subject.displayName) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            Button(
                onClick = {
                    onSaveProfile(draft)
                    onDismiss()
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("save_study_profile_button")
            ) {
                Text("Apply Study Profile")
            }
        }
    }
}
