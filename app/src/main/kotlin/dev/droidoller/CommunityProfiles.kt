package dev.droidoller

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.droidoller.core.Configuration
import dev.droidoller.core.Profile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL

private const val REPOSITORY = "github-activity/Droidoller"
private const val FOLDER = "community-profiles"
private const val COMMUNITY_BROWSE = "https://github.com/$REPOSITORY/tree/main/$FOLDER"
internal const val COMMUNITY_UPLOAD = "https://github.com/$REPOSITORY/upload/main/$FOLDER"

internal fun openCommunityPage(activity: MainActivity, page: String) {
    try {
        activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(page)))
    } catch (_: ActivityNotFoundException) {
        activity.inform("A browser is needed to open GitHub.")
    }
}

@Composable
internal fun NewProfileDialog(activity: MainActivity, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf("") }
    var base by remember { mutableStateOf<Profile?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New profile") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(name, { name = it.take(40) }, Modifier.fillMaxWidth(),
                    singleLine = true, label = { Text("Profile name") })
                Choice("Start from", base, listOf(null) + activity.profiles, { it?.name ?: "Scratch" }) { base = it }
            }
        },
        confirmButton = {
            Button(onClick = {
                activity.addProfile(Configuration.createProfile(name.trim(), base))
                onDismiss()
                activity.show(Screen.EDITOR)
            }, enabled = name.isNotBlank() && name.none { it.isISOControl() }, shape = ActionCorner) {
                Text("Create and edit")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
internal fun SubmitProfileDialog(profile: Profile, onDismiss: () -> Unit, submit: (Profile) -> Unit) {
    var author by remember(profile.id) { mutableStateOf(profile.author) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Submit to community") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Hint("Save the profile JSON, then upload it on GitHub to share it publicly.")
                OutlinedTextField(author, { author = it.take(Configuration.MAX_AUTHOR) }, Modifier.fillMaxWidth(),
                    singleLine = true, label = { Text("GitHub username or author name (optional)") })
            }
        },
        confirmButton = {
            Button(onClick = {
                onDismiss()
                submit(profile.copy(author = author.trim()))
            }, enabled = author.none { it.isISOControl() }, shape = ActionCorner) { Text("Save JSON") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

private data class CommunityEntry(val filename: String) {
    val title get() = filename.substringBeforeLast('.').replace('-', ' ').replace('_', ' ')
}

@Composable
internal fun CommunityProfilesDialog(activity: MainActivity, onDismiss: () -> Unit) {
    var query by remember { mutableStateOf("") }
    var entries by remember { mutableStateOf<List<CommunityEntry>?>(null) }
    var selected by remember { mutableStateOf<CommunityEntry?>(null) }
    var candidate by remember { mutableStateOf<Profile?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    LaunchedEffect(selected, reload) {
        val entry = selected
        error = null
        candidate = null
        try {
            if (entry != null) {
                candidate = withContext(Dispatchers.IO) {
                    val url = "https://raw.githubusercontent.com/$REPOSITORY/main/$FOLDER/${Uri.encode(entry.filename)}"
                    Configuration.import(download(url, Configuration.MAX_BYTES))
                }
            } else if (entries == null) {
                entries = withContext(Dispatchers.IO) { readCommunityEntries() }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            error = if (entry == null) "Couldn't load community profiles. Check your internet connection or open GitHub."
                else "Couldn't open this profile. It may have been removed or contain invalid JSON."
        }
    }
    val profile = candidate
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (selected == null) "Search community profiles" else profile?.name ?: selected?.title.orEmpty()) },
        text = {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                when {
                    error != null -> {
                        Hint(error.orEmpty())
                        TextButton(onClick = { reload++ }) { Text("Retry") }
                    }
                    profile != null -> {
                        if (profile.author.isNotBlank()) Hint("by ${profile.author}")
                        ControllerSurface(profile, Modifier.fillMaxWidth().height(88.dp), activity)
                    }
                    selected != null || entries == null -> Hint("Loading from GitHub…")
                    else -> {
                        OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), singleLine = true,
                            label = { Text("Search by game or layout") })
                        val results = entries.orEmpty().filter { it.title.contains(query.trim(), ignoreCase = true) }
                        if (results.isEmpty()) {
                            Hint(if (entries.isNullOrEmpty()) "No community profiles yet." else "No matching profiles.")
                        } else {
                            LazyColumn(Modifier.height(90.dp)) {
                                items(results, key = { it.filename }) { entry ->
                                    TextButton(onClick = { selected = entry }, modifier = Modifier.fillMaxWidth()) {
                                        Text(entry.title, modifier = Modifier.padding(horizontal = 4.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (profile != null) {
                Button(onClick = { activity.addProfile(profile); onDismiss() },
                    enabled = activity.profiles.size < Configuration.MAX_PROFILES, shape = ActionCorner) { Text("Import") }
            } else if (selected == null) {
                TextButton(onClick = { openCommunityPage(activity, COMMUNITY_BROWSE) }) { Text("Open on GitHub") }
            }
        },
        dismissButton = {
            TextButton(onClick = {
                if (selected != null) {
                    candidate = null
                    error = null
                    selected = null
                } else onDismiss()
            }) { Text(if (selected == null) "Close" else "Back to search") }
        },
    )
}

private fun readCommunityEntries(): List<CommunityEntry> {
    val json = JSONArray(download("https://api.github.com/repos/$REPOSITORY/contents/$FOLDER?ref=main", 1024 * 1024))
    return (0 until json.length()).mapNotNull { index ->
        val file = json.getJSONObject(index)
        val name = file.optString("name")
        if (file.optString("type") == "file" && name.endsWith(".json", ignoreCase = true) &&
            '/' !in name && '\\' !in name && file.optLong("size") in 1L..Configuration.MAX_BYTES.toLong()) {
            CommunityEntry(name)
        } else null
    }.sortedBy { it.title.lowercase() }
}

private fun download(url: String, maxBytes: Int): String {
    val connection = URL(url).openConnection() as HttpURLConnection
    try {
        connection.connectTimeout = 8_000
        connection.readTimeout = 8_000
        connection.setRequestProperty("User-Agent", "Droidoller")
        return connection.inputStream.use { it.readBoundedText(maxBytes) }
    } finally {
        connection.disconnect()
    }
}
