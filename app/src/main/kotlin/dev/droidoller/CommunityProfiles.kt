package dev.droidoller

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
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

internal fun openGitHubPage(activity: MainActivity, page: String) {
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
    AppAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Submit to community") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Hint("Sign in to GitHub in your browser. If this is your first submission, fork Droidoller once.")
                TextButton(onClick = { openGitHubPage(activity, COMMUNITY_FORK) }) { Text("Fork Droidoller") }
                OutlinedTextField(author, { author = it.take(Configuration.MAX_AUTHOR) }, Modifier.fillMaxWidth(),
                    singleLine = true, label = { Text("Author name (optional)") })
                SubmissionStep("1", "Copy JSON & open GitHub. The filename is filled in for you.")
                SubmissionStep("2", "Paste into the file editor, then tap Commit changes…")
                SubmissionStep("3", "Tap Propose changes in the pop-up, then Create pull request.")
                Hint("Your profile appears under Community after the pull request is merged.")
            }
        },
        confirmButton = {
            Button(onClick = {
                val submission = profile.copy(author = author.trim())
                activity.copy(Configuration.export(submission), "Profile JSON")
                if (submission.author != profile.author) activity.updateProfile(submission)
                openGitHubPage(activity, communityEditorUrl(submission.name))
            }, enabled = author.none { it.isISOControl() }, shape = ActionCorner) { Text("Copy JSON & open GitHub") }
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

internal data class CommunityEntry(val filename: String) {
    val title = filename.substringBeforeLast('.').replace('-', ' ').replace('_', ' ')
}

internal suspend fun loadCommunityEntries(): Result<List<CommunityEntry>> =
    withContext(Dispatchers.IO) { runCatching { readCommunityEntries() } }

internal suspend fun loadCommunityProfile(entry: CommunityEntry): Result<Profile> = withContext(Dispatchers.IO) {
    runCatching {
        val url = "https://raw.githubusercontent.com/$REPOSITORY/main/$FOLDER/${Uri.encode(entry.filename)}"
        Configuration.import(download(url, Configuration.MAX_BYTES))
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
