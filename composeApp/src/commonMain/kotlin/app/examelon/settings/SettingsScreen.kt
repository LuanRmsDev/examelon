package app.examelon.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.examelon.listenrepeat.ApiException
import app.examelon.listenrepeat.FilterChip
import app.examelon.listenrepeat.ListenRepeatApi
import app.examelon.shared.api.FilterOptions
import app.examelon.storage.rememberKeyValueStore
import app.examelon.ui.components.QuietAction
import app.examelon.ui.theme.Examelon
import app.examelon.ui.theme.Space

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(settings: UserSettings, onBack: () -> Unit) {
    val c = Examelon.colors
    val store = rememberKeyValueStore()
    val api = remember(store) { ListenRepeatApi(store) }

    var options by remember { mutableStateOf<FilterOptions?>(null) }
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(api) {
        try { options = api.filterOptions() } catch (e: ApiException) { failed = true }
    }

    Box(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.widthIn(max = 560.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(Space.s6),
            verticalArrangement = Arrangement.spacedBy(Space.s6),
        ) {
            QuietAction("Back", onBack)
            Text("Settings", style = Examelon.type.heading1, color = c.ink)

            Column(verticalArrangement = Arrangement.spacedBy(Space.s3)) {
                Text("Default accents", style = Examelon.type.heading3, color = c.ink)
                Text(
                    "Listen & repeat starts with these accents. We suggest American and British English, the most common in exams. You can still change the filters during practice.",
                    style = Examelon.type.body, color = c.inkMuted,
                )
                val o = options
                when {
                    o != null -> FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.s2), verticalArrangement = Arrangement.spacedBy(Space.s2)) {
                        o.accents.forEach { a -> FilterChip("${a.name} (${a.count})", a.name in settings.defaultAccents, true) { settings.toggleAccent(a.name) } }
                    }
                    failed -> Text("Couldn't load the accents. Check your connection and open Settings again.", style = Examelon.type.body, color = c.inkMuted)
                    else -> Text("Loading…", style = Examelon.type.body, color = c.inkMuted)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(Space.s4)) {
                    QuietAction("American & British", settings::useRecommended, enabled = settings.defaultAccents != UserSettings.RECOMMENDED_ACCENTS)
                    QuietAction("All accents", settings::clearAccents, enabled = settings.defaultAccents.isNotEmpty())
                }
            }

        }
    }
}
