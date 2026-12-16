package app.sutrika

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import kotlinx.serialization.Serializable
import java.io.File
import java.time.LocalDateTime
import java.util.UUID

@Serializable
data class SavedLink(
    val id: String = UUID.randomUUID().toString(),
    val text: String,
    val at: String = LocalDateTime.now().withNano(0).toString(),
)

object SavedLinks {
    private fun file(ctx: Context) = File(ctx.filesDir, "saved.jsonl")

    @Synchronized
    fun add(ctx: Context, text: String) {
        val line = SutrikaJson.encodeToString(SavedLink.serializer(), SavedLink(text = text.trim())).replace("\n", " ")
        file(ctx).appendText(line + "\n")
    }

    @Synchronized
    fun list(ctx: Context): List<SavedLink> {
        val f = file(ctx)
        if (!f.exists()) return emptyList()
        return f.readLines().mapNotNull { runCatching { SutrikaJson.decodeFromString(SavedLink.serializer(), it) }.getOrNull() }
    }

    @Synchronized
    fun remove(ctx: Context, id: String) {
        val keep = list(ctx).filter { it.id != id }
        file(ctx).writeText(keep.joinToString("") {
            SutrikaJson.encodeToString(SavedLink.serializer(), it).replace("\n", " ") + "\n"
        })
    }

    fun url(text: String): String? = Regex("https?://\\S+").find(text)?.value

    fun open(ctx: Context, link: SavedLink) {
        val u = url(link.text)
        val i = if (u != null) Intent(Intent.ACTION_VIEW, android.net.Uri.parse(u))
        else Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, link.text) }
        runCatching { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }
}

class ShareActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val text = listOfNotNull(
            intent?.getStringExtra(Intent.EXTRA_SUBJECT),
            intent?.getStringExtra(Intent.EXTRA_TEXT),
        ).filter { it.isNotBlank() }.distinct().joinToString(" ")
        if (text.isNotBlank()) {
            SavedLinks.add(this, text)
            Toast.makeText(this, "Saved for tomorrow", Toast.LENGTH_SHORT).show()
        }
        finish()
    }
}
