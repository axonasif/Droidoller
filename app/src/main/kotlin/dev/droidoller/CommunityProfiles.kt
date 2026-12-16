package dev.droidoller

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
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
internal const val COMMUNITY_FORK = "$PROJECT_GITHUB/fork"

internal class CommunityForkLinks private constructor(owner: String) {
    val upload = "https://github.com/$owner/$PROJECT_NAME/upload/main/$FOLDER"
    val pullRequest = "$PROJECT_GITHUB/compare/main...$owner:main?expand=1"

    companion object {
        private val githubOwner = Regex("[a-zA-Z0-9]+(?:-[a-zA-Z0-9]+)*")

        fun fromOwner(value: String): CommunityForkLinks? {
            val owner = value.trim().removePrefix("@")
            return if (owner.length <= 39 && githubOwner.matches(owner)) CommunityForkLinks(owner) else null
        }
    }
}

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
                Hint("Save the profile JSON to share it through a GitHub fork.")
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

@Composable
internal fun CommunitySubmissionLinks(activity: MainActivity, onDismiss: () -> Unit) {
    var owner by rememberSaveable { mutableStateOf("") }
    val links = CommunityForkLinks.fromOwner(owner)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Share your profile on GitHub") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Hint("Your JSON is saved. On GitHub, create or reuse a fork named Droidoller.")
                TextButton(onClick = { openGitHubPage(activity, COMMUNITY_FORK) }) { Text("Fork Droidoller") }
                OutlinedTextField(owner, { owner = it.take(40) }, Modifier.fillMaxWidth(),
                    singleLine = true, label = { Text("Fork owner") },
                    supportingText = {
                        Text(if (owner.isNotBlank() && links == null) "Enter a valid GitHub username or organization."
                            else "Your GitHub username or organization")
                    },
                    isError = owner.isNotBlank() && links == null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                )
                Hint("Upload the saved JSON to community-profiles in your fork and commit it to main. Then open a pull request.")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(onClick = { links?.let { openGitHubPage(activity, it.upload) } },
                        enabled = links != null) { Text("Upload JSON") }
                    TextButton(onClick = { links?.let { openGitHubPage(activity, it.pullRequest) } },
                        enabled = links != null) { Text("Open pull request") }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
    )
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
