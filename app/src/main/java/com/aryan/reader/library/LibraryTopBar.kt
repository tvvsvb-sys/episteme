package com.aryan.reader.library

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.aryan.reader.R
import com.aryan.reader.ui.theme.EpistemeSizes

internal class LibrarySearch(
    val query: String,
    val onQuery: (String) -> Unit,
    val insideBooks: Boolean,
    val onInsideBooks: (Boolean) -> Unit,
)

/**
 * One row above every section. Home shows the search field; the other sections show their name,
 * the way back and their own main action.
 */
@Composable
internal fun LibraryTopBar(
    layout: LibraryLayout,
    title: String?,
    onBack: (() -> Unit)?,
    search: LibrarySearch?,
    modifier: Modifier = Modifier,
    actions: @Composable () -> Unit,
) {
    val compact = layout == LibraryLayout.COMPACT
    var focused by remember { mutableStateOf(false) }
    Column(
        modifier.fillMaxWidth().statusBarsPadding()
            .padding(start = if (compact) 12.dp else 8.dp, end = if (compact) 12.dp else 24.dp, top = if (compact) 8.dp else 12.dp),
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = EpistemeSizes.button),
            horizontalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (search != null) {
                SearchField(search, focused, { focused = it }, if (compact) Modifier.weight(1f) else Modifier.weight(1f, fill = false).widthIn(max = 420.dp))
                if (!compact) Spacer(Modifier.weight(0.001f))
            } else {
                LibraryTitle(title.orEmpty(), onBack, Modifier.weight(1f))
            }
            actions()
        }
        if (search != null && (focused || search.query.isNotEmpty())) InsideBooksSwitch(search)
    }
}

@Composable
private fun SearchField(search: LibrarySearch, focused: Boolean, onFocus: (Boolean) -> Unit, modifier: Modifier) {
    val colors = libraryColors
    val focus = LocalFocusManager.current
    val hint = stringResource(R.string.library_search_hint)
    BasicTextField(
        value = search.query,
        onValueChange = search.onQuery,
        modifier = modifier.onFocusChanged { onFocus(it.isFocused) }.semantics { contentDescription = hint }.testTag("UnifiedLibrarySearch"),
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.ink),
        cursorBrush = SolidColor(colors.accent),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
        decorationBox = { field ->
            Row(
                Modifier.fillMaxWidth().heightIn(min = EpistemeSizes.button).clip(CircleShape).background(colors.panel)
                    .border(if (focused) 2.5.dp else 1.dp, if (focused) colors.accent else colors.edge, CircleShape)
                    .padding(start = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(LibraryIcons.Search, null, Modifier.size(EpistemeSizes.icon), tint = colors.ink)
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (search.query.isEmpty()) {
                        Text(hint, style = MaterialTheme.typography.bodyLarge, color = colors.inkSoft, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    field()
                }
                if (search.query.isNotEmpty() || focused) {
                    LibraryIconButton(LibraryIcons.Close, stringResource(R.string.content_desc_clear_query), {
                        search.onQuery("")
                        focus.clearFocus()
                    })
                }
            }
        },
    )
}

@Composable
private fun InsideBooksSwitch(search: LibrarySearch) {
    val colors = libraryColors
    Row(
        Modifier.padding(top = 10.dp).widthIn(max = 330.dp).fillMaxWidth().clip(CircleShape).background(colors.panel)
            .border(1.dp, colors.edge, CircleShape)
            .toggleable(search.insideBooks, role = Role.Switch, onValueChange = search.onInsideBooks)
            .heightIn(min = EpistemeSizes.button)
            .padding(start = 16.dp, end = 10.dp)
            .testTag("UnifiedLibrarySearchInsideFiles"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(R.string.unified_library_search_inside_files), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, color = colors.ink)
        Switch(checked = search.insideBooks, onCheckedChange = null)
    }
}
