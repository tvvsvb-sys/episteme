/*
 * Episteme Reader - A native Android document reader.
 * Copyright (C) 2026 Episteme
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as
 * published by the Free Software Foundation, either version 3 of the
 * License, or (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 *
 * mail: epistemereader@gmail.com
 */
package com.aryan.reader.library

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.aryan.reader.R
import com.aryan.reader.ui.theme.EpistemeShapes

/** The whole name is selected, so that typing replaces it at once. */
@Composable
private fun NameField(value: TextFieldValue, label: Int, onChange: (TextFieldValue) -> Unit, onDone: () -> Unit, modifier: Modifier = Modifier) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        modifier = modifier.fillMaxWidth(),
        label = { Text(stringResource(label)) },
        singleLine = true,
        shape = EpistemeShapes.button,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { onDone() }),
    )
}

private fun selected(text: String) = TextFieldValue(text, TextRange(0, text.length))

/** Asks for the name of a new note and, if wanted, its subject. [subjects] are ids with their names. */
@Composable
internal fun NewNoteDialog(
    suggestedName: String,
    subjects: List<Pair<String, String>>,
    onCreate: (name: String, subjectId: String?, newSubject: String?) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember { mutableStateOf(selected(suggestedName)) }
    var subject by remember { mutableStateOf<String?>(null) }
    var isNewSubject by remember { mutableStateOf(false) }
    var newSubject by remember { mutableStateOf(TextFieldValue()) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    fun create() = onCreate(name.text.trim().ifEmpty { suggestedName }, subject, newSubject.text.takeIf { isNewSubject })
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.note_new)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                NameField(name, R.string.note_name_label, { name = it }, ::create, Modifier.focusRequester(focus).testTag("NewNoteName"))
                Text(stringResource(R.string.note_subject), style = MaterialTheme.typography.titleSmall)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LibraryPill(stringResource(R.string.note_no_subject), { subject = null; isNewSubject = false }, primary = subject == null && !isNewSubject, height = 40.dp)
                    LibraryPill(stringResource(R.string.note_new_subject), { subject = null; isNewSubject = true }, icon = LibraryIcons.Add, primary = isNewSubject, height = 40.dp)
                    subjects.forEach { (id, title) ->
                        LibraryPill(title, { subject = id; isNewSubject = false }, primary = subject == id, height = 40.dp)
                    }
                }
                if (isNewSubject) NameField(newSubject, R.string.note_subject_name, { newSubject = it }, ::create)
            }
        },
        confirmButton = { TextButton(::create) { Text(stringResource(R.string.note_create)) } },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

@Composable
internal fun RenameNoteDialog(currentName: String, onRename: (String) -> Unit, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf(selected(currentName)) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    fun rename() = name.text.trim().let { if (it.isEmpty()) onDismiss() else onRename(it) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.note_rename)) },
        text = { NameField(name, R.string.note_name_label, { name = it }, ::rename, Modifier.focusRequester(focus)) },
        confirmButton = { TextButton(::rename) { Text(stringResource(R.string.action_rename)) } },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}
