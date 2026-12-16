package app.sutrika.admin

import android.app.admin.DeviceAdminReceiver
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent

class AdminReceiver : DeviceAdminReceiver() {
    override fun onEnabled(context: Context, intent: Intent) {
        Owner.setup(context)
    }
}

object Owner {
    fun setup(ctx: Context) {
        runCatching {
            val dpm = ctx.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
            if (!dpm.isDeviceOwnerApp(ctx.packageName)) return
            val who = ComponentName(ctx, AdminReceiver::class.java)
            if (!dpm.isBackupServiceEnabled(who)) dpm.setBackupServiceEnabled(who, true)
        }
    }
}
