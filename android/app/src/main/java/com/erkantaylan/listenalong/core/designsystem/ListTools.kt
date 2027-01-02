package com.erkantaylan.listenalong.core.designsystem

import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.lazy.LazyListState
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/** One way to sort a list. [directional]: choosing it again flips the direction. */
data class SortChoice(val key: String, val label: String, val directional: Boolean = true)

/** What a list is sorted by now. */
data class SortState(val choices: List<SortChoice>, val key: String, val ascending: Boolean, val onSort: (String) -> Unit)

/** Whether a list's search field is open. Kept by the screen, so the field survives being scrolled away. */
@Stable
class ListSearch internal constructor(openState: androidx.compose.runtime.MutableState<Boolean>) {
    var open by openState
    /** Set when the button opened it: the field takes the focus once. */
    internal var wantsFocus by mutableStateOf(false)
    fun show() {
        wantsFocus = true
        open = true
    }
}

/** The state of a list's search. Back closes the field (and clears it) before it leaves the page. */
@Composable
fun rememberListSearch(query: String, onQuery: (String) -> Unit): ListSearch {
    val open = rememberSaveable { mutableStateOf(query.isNotEmpty()) }
    val search = remember { ListSearch(open) }
    BackHandler(enabled = search.open) {
        onQuery("")
        search.open = false
    }
    return search
}

/**
 * The same tools over every list: search, sort, and what the list adds at the
 * end ([trailing]: Shuffle and Play where there is no page header). The
 * search button opens into a full-width field; the sort button then moves to
 * its own line with the count ("12 of 320 songs").
 */
@Composable
fun ListTools(
    search: ListSearch,
    query: String,
    onQuery: (String) -> Unit,
    placeholder: String,
    sort: SortState?,
    modifier: Modifier = Modifier,
    /** Muted, before the trailing buttons: "430 songs", or "12 of 320 songs" while searching. */
    count: String? = null,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    var sorting by remember { mutableStateOf(false) }
    Column(modifier.fillMaxWidth()) {
        if (search.open) {
            val focus = remember { FocusRequester() }
            val keyboard = LocalSoftwareKeyboardController.current
            LaunchedEffect(Unit) {
                if (search.wantsFocus) {
                    search.wantsFocus = false
                    runCatching { focus.requestFocus() }
                }
            }
            TextInput(
                value = query, onValueChange = onQuery, placeholder = placeholder, tag = "list-search", search = true,
                fieldModifier = Modifier.focusRequester(focus), onSubmit = { keyboard?.hide() },
                onClear = { if (query.isEmpty()) search.open = false else onQuery("") },
                modifier = Modifier.padding(horizontal = Dimens.inset, vertical = 4.dp),
            )
        }
        Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(start = 4.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            if (!search.open) IconAction(AppIcons.Search, placeholder, tag = "search", onClick = search::show)
            if (sort != null) SortButton(sort) { sorting = true }
            if (count != null) {
                Text(count, style = Type.meta, color = Palette.fg3, maxLines = 1, overflow = TextOverflow.Ellipsis,
                     modifier = Modifier.weight(1f).padding(horizontal = if (sort == null && search.open) 12.dp else 4.dp).testTag("count")
                         .semantics { if (query.isNotBlank()) liveRegion = LiveRegionMode.Polite })
            } else Spacer(Modifier.weight(1f))
            trailing()
        }
    }
    if (sorting && sort != null) SortSheet(sort) { sorting = false }
}

@Composable
private fun SortButton(sort: SortState, onClick: () -> Unit) {
    val now = sort.choices.firstOrNull { it.key == sort.key } ?: return
    Row(
        Modifier.pressable(PillShape, onClick = onClick).heightIn(min = Dimens.touchTarget).padding(horizontal = 12.dp)
            .semantics(mergeDescendants = true) { contentDescription = "Sort: ${now.label}" + if (now.directional) (if (sort.ascending) ", ascending" else ", descending") else "" }
            .testTag("sort"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(AppIcons.Sort, contentDescription = null, tint = Palette.fg2, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text(now.label, style = Type.metaMedium, color = Palette.fg2, maxLines = 1)
        if (now.directional) {
            Spacer(Modifier.width(4.dp))
            Icon(if (sort.ascending) AppIcons.ArrowUp else AppIcons.ArrowDown, contentDescription = null, tint = Palette.fg2, modifier = Modifier.size(16.dp))
        }
    }
}

@Composable
private fun SortSheet(sort: SortState, onDismiss: () -> Unit) {
    AppSheet(onDismiss, tag = "sort-sheet", header = { SheetHeader("Sort by", null) }) { close ->
        sort.choices.forEach { choice ->
            val chosen = choice.key == sort.key
            SheetItem(
                choice.label, icon = null, tag = "sort:${choice.key}", chosen = chosen,
                trailing = when {
                    !chosen -> null
                    !choice.directional -> AppIcons.Check
                    sort.ascending -> AppIcons.ArrowUp
                    else -> AppIcons.ArrowDown
                },
            ) { close { if (!chosen || choice.directional) sort.onSort(choice.key) } }
        }
    }
}

/**
 * For a page that is search results: another [search] starts at the top, and
 * stays there as its [results] come in. (A lazy list holds on to the row that
 * was first, so an answer with new rows above it would open scrolled down.)
 * Once the list was dragged it is left alone, also when coming back to it.
 */
@Composable
fun ResultsFromTop(list: LazyListState, search: String, results: Any?, onDrag: () -> Unit) {
    var shownFor by rememberSaveable { mutableStateOf(search) }
    var moved by rememberSaveable { mutableStateOf(false) }
    val dragged by list.interactionSource.collectIsDraggedAsState()
    LaunchedEffect(dragged) {
        if (dragged) {
            moved = true
            onDrag()
        }
    }
    LaunchedEffect(search, results) {
        if (search != shownFor) {
            shownFor = search
            moved = false
        }
        if (!moved) list.scrollToItem(0)
    }
}

/** "No songs match “...”" with Clear search. */
@Composable
fun NoMatch(what: String, query: String, onClear: () -> Unit) {
    EmptyState("No $what match “${query.trim()}”") { SecondaryButton("Clear search", onClear, tag = "clear-search") }
}
