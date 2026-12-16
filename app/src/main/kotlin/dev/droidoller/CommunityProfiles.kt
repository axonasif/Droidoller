package dev.droidoller

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.droidoller.core.Configuration
import dev.droidoller.core.Profile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL

private const val PROJECT_NAME = "Droidoller"
private const val REPOSITORY = "github-activity/$PROJECT_NAME"
internal const val PROJECT_GITHUB = "https://github.com/$REPOSITORY"
private const val FOLDER = "community-profiles"
internal const val COMMUNITY_BROWSE = "$PROJECT_GITHUB/tree/main/$FOLDER"
private const val COMMUNITY_FORK = "$PROJECT_GITHUB/fork"

internal fun communityEditorUrl(profileName: String) =
    "$PROJECT_GITHUB/new/main/$FOLDER?filename=${profileFilename(profileName)}"

internal fun openGitHubPage(activity: MainActivity, page: String, toast: String? = null): Boolean =
    try {
        activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(page)))
        if (toast != null) Toast.makeText(activity, toast, Toast.LENGTH_LONG).show()
        true
    } catch (_: ActivityNotFoundException) {
        activity.inform("A browser is needed to open GitHub.")
        false
    }

@Composable
internal fun NewProfileDialog(activity: MainActivity, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf("") }
    var base by remember { mutableStateOf<Profile?>(null) }
    AppAlertDialog(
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
internal fun SubmitProfileDialog(activity: MainActivity, profile: Profile, onDismiss: () -> Unit) {
    var author by rememberSaveable(profile.id) { mutableStateOf(profile.author) }
    var forkOpened by rememberSaveable { mutableStateOf(false) }
    var forkConfirmed by remember { mutableStateOf(activity.storage.communityForkConfirmed) }
    fun openFork() {
        if (openGitHubPage(activity, COMMUNITY_FORK, "Create your fork, then return to Droidoller.")) {
            forkOpened = true
        }
    }
    fun confirmFork() {
        activity.storage.communityForkConfirmed = true
        forkConfirmed = true
    }
    AppAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Submit to community") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                if (forkConfirmed) {
                    OutlinedTextField(author, { author = it.take(Configuration.MAX_AUTHOR) }, Modifier.fillMaxWidth(),
                        singleLine = true, label = { Text("Author name (optional)") })
                    SubmissionStep("1", "Paste the copied JSON into the new file on GitHub. The filename is filled in.")
                    SubmissionStep("2", "Tap Commit changes…, then Propose changes in the pop-up.")
                    SubmissionStep("3", "Tap Create pull request and submit it. Your layout appears in Community after it’s merged.")
                    TextButton(onClick = ::openFork) { Text("Open fork setup") }
                } else {
                    SectionTitle("Set up your GitHub fork")
                    Text(
                        if (forkOpened) "Once GitHub has created your fork, return here and tap My fork is ready."
                        else "Open GitHub, sign in, and tap Create fork. Then come back to Droidoller to share your layout.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    if (forkOpened) {
                        TextButton(onClick = ::openFork) { Text("Reopen GitHub fork page") }
                    } else {
                        TextButton(onClick = ::confirmFork) { Text("I already have a fork") }
                    }
                }
            }
        },
        confirmButton = {
            if (forkConfirmed) {
                Button(onClick = {
                    val submission = profile.copy(author = author.trim())
                    activity.copy(Configuration.export(submission), "Profile JSON")
                    if (submission.author != profile.author) activity.updateProfile(submission)
                    openGitHubPage(activity, communityEditorUrl(submission.name),
                        "JSON copied. Paste into the new file, then propose changes.")
                }, enabled = author.none { it.isISOControl() }, shape = ActionCorner) { Text("Copy JSON & open GitHub") }
            } else if (forkOpened) {
                Button(onClick = ::confirmFork, shape = ActionCorner) { Text("My fork is ready") }
            } else {
                Button(onClick = ::openFork, shape = ActionCorner) { Text("Fork Droidoller") }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } },
    )
}

@Composable
private fun SubmissionStep(number: String, instructions: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        Text(number, color = Accent, style = MaterialTheme.typography.labelLarge)
        Text(instructions, style = MaterialTheme.typography.bodyMedium)
    }
}

internal data class CommunityEntry(
    val filename: String,
    val name: String? = null,
    val description: String = "",
    val author: String = "",
) {
    val title get() = name ?: filename.substringBeforeLast('.').replace('-', ' ').replace('_', ' ')
}

internal suspend fun loadCommunityEntries(): Result<List<CommunityEntry>> =
    withContext(Dispatchers.IO) { runCatching { readCommunityEntries() } }

internal suspend fun loadCommunityProfile(entry: CommunityEntry): Result<Profile> = withContext(Dispatchers.IO) {
    runCatching {
        val url = "https://raw.githubusercontent.com/$REPOSITORY/main/$FOLDER/${Uri.encode(entry.filename)}"
        Configuration.import(download(url, Configuration.MAX_BYTES))
    }
}

internal suspend fun loadCommunityDescriptions(entries: List<CommunityEntry>, onLoaded: (CommunityEntry) -> Unit) {
    for (batch in entries.chunked(4)) {
        coroutineScope {
            batch.map { entry ->
                async {
                    loadCommunityProfile(entry).getOrNull()?.let {
                        onLoaded(entry.copy(name = it.name, description = it.description.orEmpty(), author = it.author))
                    }
                }
            }.awaitAll()
        }
    }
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
