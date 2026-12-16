package app.sutrika

import android.content.Context
import kotlinx.serialization.Serializable
import java.io.File
import java.time.LocalDateTime
import java.util.UUID
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

object Totp {
    private const val ALPHA = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"

    fun decode(b32: String): ByteArray? {
        val clean = b32.trim().uppercase().replace("=", "").replace(" ", "")
        if (clean.isEmpty() || clean.any { it !in ALPHA }) return null
        val out = java.io.ByteArrayOutputStream()
        var buf = 0
        var bits = 0
        clean.forEach { c ->
            buf = (buf shl 5) or ALPHA.indexOf(c)
            bits += 5
            if (bits >= 8) {
                out.write((buf shr (bits - 8)) and 0xFF)
                bits -= 8
            }
        }
        return out.toByteArray()
    }

    fun code(key: ByteArray, step: Long): String {
        val msg = ByteArray(8) { i -> (step shr (56 - 8 * i)).toByte() }
        val mac = Mac.getInstance("HmacSHA1").apply { init(SecretKeySpec(key, "HmacSHA1")) }
        val h = mac.doFinal(msg)
        val o = h[h.size - 1].toInt() and 0x0F
        val bin = ((h[o].toInt() and 0x7F) shl 24) or ((h[o + 1].toInt() and 0xFF) shl 16) or
            ((h[o + 2].toInt() and 0xFF) shl 8) or (h[o + 3].toInt() and 0xFF)
        return (bin % 1_000_000).toString().padStart(6, '0')
    }

    fun step(nowMs: Long = System.currentTimeMillis()): Long = nowMs / 30_000L

    fun match(secret: String, input: String, after: Long, nowMs: Long = System.currentTimeMillis()): Long? {
        val key = decode(secret) ?: return null
        val typed = input.filter { it.isDigit() }
        if (typed.length != 6) return null
        val now = step(nowMs)
        return (now - 2..now + 1).firstOrNull { it > after && code(key, it) == typed }
    }
}

@Serializable
data class Guardian(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val pass: String,
    val admin: String,
    val added: String = LocalDateTime.now().withNano(0).toString(),
    val lastPass: Long = 0,
    val lastAdmin: Long = 0,
)

@Serializable
data class GuardianLog(val at: String, val text: String)

@Serializable
data class GuardianState(
    val guardians: List<Guardian> = emptyList(),
    val resetAt: String? = null,
    val log: List<GuardianLog> = emptyList(),
)

data class GuardianQr(val name: String, val pass: String, val admin: String)

object Guardians {
    const val MAX = 2
    const val PAGE = "https://yadavankur.github.io/Sutrika/guardian.html"

    private fun file(ctx: Context) = File(ctx.filesDir, "guardians.json")

    @Synchronized
    fun load(ctx: Context): GuardianState {
        val f = file(ctx)
        var s = if (!f.exists()) GuardianState()
        else runCatching { SutrikaJson.decodeFromString(GuardianState.serializer(), f.readText()) }.getOrDefault(GuardianState())
        val r = s.resetAt?.let { runCatching { LocalDateTime.parse(it) }.getOrNull() }
        if (r != null && !LocalDateTime.now().isBefore(r)) {
            s = GuardianState(log = s.log + entry("Family codes reset; set them up again"))
            save(ctx, s)
        }
        return s
    }

    @Synchronized
    fun save(ctx: Context, s: GuardianState) {
        val tmp = File(ctx.filesDir, "guardians.json.tmp")
        tmp.writeText(SutrikaJson.encodeToString(GuardianState.serializer(), s.copy(log = s.log.takeLast(30))))
        if (!tmp.renameTo(file(ctx))) { file(ctx).delete(); tmp.renameTo(file(ctx)) }
    }

    private fun entry(text: String) = GuardianLog(LocalDateTime.now().withNano(0).toString(), text)

    fun parse(raw: String?): GuardianQr? {
        val p = raw?.trim()?.split('|') ?: return null
        if (p.size != 4 || p[0] != "SUTRIKA1") return null
        val name = p[1].trim().take(30)
        if (name.isEmpty() || Totp.decode(p[2]) == null || Totp.decode(p[3]) == null) return null
        return GuardianQr(name, p[2], p[3])
    }

    fun usePass(ctx: Context, code: String): Guardian? = use(ctx, code, admin = false, except = null)

    fun useAdmin(ctx: Context, code: String, except: String? = null): Guardian? = use(ctx, code, admin = true, except = except)

    @Synchronized
    private fun use(ctx: Context, code: String, admin: Boolean, except: String?): Guardian? {
        val s = load(ctx)
        s.guardians.filter { it.id != except }.forEach { g ->
            val st = if (admin) Totp.match(g.admin, code, g.lastAdmin) else Totp.match(g.pass, code, g.lastPass)
            if (st != null) {
                val ng = if (admin) g.copy(lastAdmin = st) else g.copy(lastPass = st)
                save(ctx, s.copy(guardians = s.guardians.map { if (it.id == g.id) ng else it },
                    log = s.log + entry("${g.name}'s ${if (admin) "admin" else "pass"} code used")))
                return ng
            }
        }
        return null
    }

    fun confirms(qr: GuardianQr, passCode: String, adminCode: String): Boolean =
        Totp.match(qr.pass, passCode, 0) != null && Totp.match(qr.admin, adminCode, 0) != null

    @Synchronized
    fun add(ctx: Context, qr: GuardianQr, replacing: String?) {
        val s = load(ctx)
        val old = s.guardians.firstOrNull { it.id == replacing }
        val kept = s.guardians.filter { it.id != replacing }.take(MAX - 1)
        val g = Guardian(name = qr.name, pass = qr.pass, admin = qr.admin)
        save(ctx, s.copy(guardians = kept + g,
            log = s.log + entry(if (old != null) "${old.name}'s codes replaced by ${g.name}'s new phone" else "${g.name} added as guardian")))
    }

    @Synchronized
    fun startReset(ctx: Context) {
        val s = load(ctx)
        val at = LocalDateTime.now().plusDays(3).withNano(0)
        save(ctx, s.copy(resetAt = at.toString(), log = s.log + entry("Full reset started; takes effect $at")))
    }

    @Synchronized
    fun cancelReset(ctx: Context) {
        val s = load(ctx)
        save(ctx, s.copy(resetAt = null, log = s.log + entry("Full reset cancelled")))
    }

    fun recent(ctx: Context, hours: Long = 24): List<GuardianLog> {
        val since = LocalDateTime.now().minusHours(hours)
        return load(ctx).log.filter { runCatching { LocalDateTime.parse(it.at).isAfter(since) }.getOrDefault(false) }
    }
}
