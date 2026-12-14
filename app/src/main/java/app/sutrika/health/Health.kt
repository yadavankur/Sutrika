package app.sutrika.health

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

data class StepRec(val start: Instant, val end: Instant, val count: Long, val origin: String)

object Health {

    const val DEFAULT_WATCH = "com.fitbit.FitbitMobile"

    val PERMS = setOf(HealthPermission.getReadPermission(StepsRecord::class))

    fun available(ctx: Context): Boolean =
        HealthConnectClient.getSdkStatus(ctx) == HealthConnectClient.SDK_AVAILABLE

    suspend fun granted(ctx: Context): Boolean =
        available(ctx) && HealthConnectClient.getOrCreate(ctx).permissionController
            .getGrantedPermissions().containsAll(PERMS)

    suspend fun steps(ctx: Context, from: LocalDate, toInclusive: LocalDate): List<StepRec> {
        val zone = ZoneId.systemDefault()
        val client = HealthConnectClient.getOrCreate(ctx)
        val out = mutableListOf<StepRec>()
        var token: String? = null
        do {
            val resp = client.readRecords(
                ReadRecordsRequest(
                    recordType = StepsRecord::class,
                    timeRangeFilter = TimeRangeFilter.between(
                        from.atStartOfDay(zone).toInstant(),
                        toInclusive.plusDays(1).atStartOfDay(zone).toInstant(),
                    ),
                    pageToken = token,
                )
            )
            resp.records.forEach {
                out += StepRec(it.startTime, it.endTime, it.count, it.metadata.dataOrigin.packageName)
            }
            token = resp.pageToken
        } while (token != null)
        return out
    }

    fun watchOrigin(ctx: Context): String =
        ctx.getSharedPreferences("sutrika", Context.MODE_PRIVATE).getString("watch_origin", DEFAULT_WATCH) ?: DEFAULT_WATCH

    fun setWatchOrigin(ctx: Context, pkg: String) =
        ctx.getSharedPreferences("sutrika", Context.MODE_PRIVATE).edit().putString("watch_origin", pkg).apply()
}
