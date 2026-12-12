package com.madeso.guru.ui.icons

import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.collectAsState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import android.content.Context
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.BrokenImage
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavController
import com.madeso.guru.domain.DisplayIcon
import com.madeso.guru.domain.DisplayIconInfo
import com.madeso.guru.domain.DisplayIcons
import com.madeso.guru.ui.common.BackTopBar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The icon's image, or null when the icon library doesn't have it (e.g. an id from a newer catalog). */
val DisplayIcon.vectorOrNull: ImageVector? get() = displayIconVector(id)

/** The icon's image, or a broken image icon when the library doesn't have it. */
val DisplayIcon.vector: ImageVector get() = vectorOrNull ?: Icons.Filled.BrokenImage

/** The icon catalog from `assets/display_icons.tsv`, read once. */
object DisplayIconCatalog {
    @Volatile
    private var cached: List<DisplayIconInfo>? = null

    val loaded: List<DisplayIconInfo>? get() = cached

    suspend fun load(context: Context): List<DisplayIconInfo> = cached ?: withContext(Dispatchers.IO) {
        val text = context.assets.open(ASSET).bufferedReader().use { it.readText() }
        DisplayIcons.parse(text).filter { it.icon.vectorOrNull != null }.also { cached = it }
    }

    private const val ASSET = "display_icons.tsv"
}

/**
 * The chosen icon and a button that opens the icon picker. [placeholder] is shown when no icon is chosen
 * (e.g. the gear kind's icon); without one an empty circle is shown.
 */
@Composable
fun DisplayIconField(icon: DisplayIcon?, onChoose: () -> Unit, modifier: Modifier = Modifier, placeholder: ImageVector? = null) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Box(
            Modifier.size(48.dp).background(MaterialTheme.colorScheme.secondaryContainer, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            val image = icon?.vector ?: placeholder
            if (image != null) {
                Icon(image, contentDescription = icon?.label ?: "Default icon", tint = MaterialTheme.colorScheme.onSecondaryContainer)
            }
        }
        OutlinedButton(onClick = onChoose) { Text("Choose icon") }
    }
}

/** Saved state key of the icon returned by the picker; an empty string means "no icon". */
private const val PICKED_DISPLAY_ICON = "picked_display_icon"

/**
 * Connects a screen to the icon picker: [open] shows it, and the choice arrives once as [picked] until [consume]
 * is called. [picked] is "" when the user chose no icon.
 */
class DisplayIconPick(
    val picked: String?,
    val open: (current: DisplayIcon?, clearLabel: String?) -> Unit,
    val consume: () -> Unit,
) {
    companion object {
        /** For previews and screens shown outside navigation. */
        val None = DisplayIconPick(null, { _, _ -> }, {})
    }
}

/** A [DisplayIconPick] for the screen of [entry]; [route] builds the picker's route. */
@Composable
fun rememberDisplayIconPick(
    entry: NavBackStackEntry,
    navController: NavController,
    route: (DisplayIcon?, String?) -> String,
): DisplayIconPick {
    val handle = entry.savedStateHandle
    val picked by handle.getStateFlow<String?>(PICKED_DISPLAY_ICON, null).collectAsStateWithLifecycle()
    return DisplayIconPick(
        picked = picked,
        open = { current, clearLabel -> navController.navigate(route(current, clearLabel)) },
        consume = { handle[PICKED_DISPLAY_ICON] = null },
    )
}

/** Route arguments for the picker: the current icon and the label of the "no icon" choice (none when null). */
object DisplayIconPickerArgs {
    const val SELECTED = "selected"
    const val CLEAR = "clear"
    const val ROUTE = "icon-picker?$SELECTED={$SELECTED}&$CLEAR={$CLEAR}"

    fun route(selected: DisplayIcon?, clearLabel: String?): String = buildList {
        selected?.let { add("$SELECTED=${Uri.encode(it.id)}") }
        clearLabel?.let { add("$CLEAR=${Uri.encode(it)}") }
    }.let { "icon-picker" + if (it.isEmpty()) "" else "?" + it.joinToString("&") }
}

/** Returns [icon] (null for no icon) to the screen below the picker and closes the picker. */
fun NavController.returnPickedDisplayIcon(icon: DisplayIcon?) {
    previousBackStackEntry?.savedStateHandle?.set(PICKED_DISPLAY_ICON, icon?.id ?: "")
    popBackStack()
}

/** Whether this screen is the one in front: its back stack entry is resumed. */
@Composable
fun isScreenInFront(): Boolean {
    val state by LocalLifecycleOwner.current.lifecycle.currentStateFlow.collectAsState()
    return state.isAtLeast(Lifecycle.State.RESUMED)
}

/**
 * Hosts a dialog that opens the picker; [key] identifies what the dialog edits, null when it is closed.
 *
 * The dialog is only shown while the screen is in front: during a predictive back gesture on the picker, the
 * screen below is drawn as a preview, and a dialog window shown in that preview takes the gesture over and
 * cancels the back. Hiding it removes it from composition while the screen lives on, which would drop its
 * `rememberSaveable` drafts, so they are kept in a [rememberSaveableStateHolder] under [key] and forgotten only
 * when [key] changes (the dialog was closed or another item opened).
 */
@Composable
fun PickerDialogHost(key: Any?, content: @Composable () -> Unit) {
    val holder = rememberSaveableStateHolder()
    var previous by rememberSaveable { mutableStateOf(key) }
    LaunchedEffect(key) {
        previous?.takeIf { it != key }?.let(holder::removeState)
        previous = key
    }
    if (key != null && isScreenInFront()) holder.SaveableStateProvider(key, content)
}

/** Applies an icon returned by the picker once; null means the user chose no icon. */
@Composable
fun PickedDisplayIconEffect(pick: DisplayIconPick, onPicked: (DisplayIcon?) -> Unit) {
    LaunchedEffect(pick.picked) {
        pick.picked?.let {
            onPicked(DisplayIcon.fromStored(it))
            pick.consume()
        }
    }
}

/**
 * Every icon, under category headers, with search and a category filter. Tapping one returns it. When
 * [clearLabel] is set, a first row with that label returns no icon.
 */
@Composable
fun DisplayIconPickerScreen(
    selected: DisplayIcon?,
    clearLabel: String?,
    onBack: () -> Unit,
    onPicked: (DisplayIcon?) -> Unit,
) {
    val context = LocalContext.current
    val catalog by produceState(DisplayIconCatalog.loaded) { value = DisplayIconCatalog.load(context) }
    var query by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableStateOf<String?>(null) }
    val focusManager = LocalFocusManager.current
    val gridState = rememberLazyGridState()

    Scaffold(topBar = { BackTopBar("Choose icon", onBack) }) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search icons") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) { Icon(Icons.Filled.Close, contentDescription = "Clear search") }
                    }
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            )
            val icons = catalog
            if (icons == null) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                return@Column
            }
            // Chips offer the categories that have matches for the search.
            val allGroups = remember(icons, query) { DisplayIcons.group(icons, query) }
            val groups = remember(allGroups, category) { if (category == null) allGroups else allGroups.filter { it.category == category } }
            LaunchedEffect(query, category) { gridState.scrollToItem(0) }
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item { FilterChip(selected = category == null, onClick = { category = null }, label = { Text("All") }) }
                items(allGroups, key = { it.category }) { group ->
                    FilterChip(
                        selected = category == group.category,
                        onClick = { category = if (category == group.category) null else group.category },
                        label = { Text("${group.label} (${group.icons.size})") },
                    )
                }
            }
            LazyVerticalGrid(
                columns = GridCells.Adaptive(76.dp),
                state = gridState,
                contentPadding = PaddingValues(start = 8.dp, end = 8.dp, bottom = 16.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                if (clearLabel != null && query.isBlank()) {
                    item(key = "clear", span = { GridItemSpan(maxLineSpan) }) {
                        ListItem(
                            headlineContent = { Text(clearLabel) },
                            leadingContent = { Icon(Icons.Filled.Block, contentDescription = null) },
                            trailingContent = { if (selected == null) Icon(Icons.Filled.Check, contentDescription = "Selected") },
                            colors = if (selected == null) {
                                ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
                            } else {
                                ListItemDefaults.colors()
                            },
                            modifier = Modifier.clickable { onPicked(null) },
                        )
                    }
                }
                if (groups.isEmpty()) {
                    item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
                        Text(
                            "No icons match \"$query\"",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(32.dp),
                        )
                    }
                }
                for (group in groups) {
                    item(key = "header-${group.category}", span = { GridItemSpan(maxLineSpan) }) {
                        Text(
                            group.label,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 12.dp).semantics { heading() },
                        )
                    }
                    items(group.icons, key = { "${group.category}/${it.icon.id}" }) { info ->
                        IconCell(info.icon, info.icon == selected) { onPicked(info.icon) }
                    }
                }
            }
        }
    }
}

@Composable
private fun IconCell(icon: DisplayIcon, isSelected: Boolean, onClick: () -> Unit) {
    Column(
        Modifier
            .padding(2.dp)
            .background(
                if (isSelected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surface,
                RoundedCornerShape(12.dp),
            )
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon.vector, contentDescription = null, modifier = Modifier.size(28.dp))
        Text(
            icon.label,
            style = MaterialTheme.typography.labelSmall,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}
