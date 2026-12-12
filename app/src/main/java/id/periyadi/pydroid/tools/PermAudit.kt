package id.periyadi.pydroid.tools

import android.Manifest
import android.app.AppOpsManager
import android.app.admin.DevicePolicyManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import id.periyadi.pydroid.util.tr
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/** Kelompok izin yang diaudit, dengan bobot risiko. */
enum class PermGroup(val idL: String, val enL: String, val weight: Int) {
    ACCESSIBILITY("Aksesibilitas", "Accessibility", 5),
    ADMIN("Admin perangkat", "Device admin", 5),
    NOTIF_READ("Baca notifikasi", "Read notifications", 4),
    SMS("SMS", "SMS", 4),
    ALL_FILES("Semua file", "All files", 3),
    INSTALL("Pasang aplikasi", "Install apps", 3),
    LOCATION_BG("Lokasi (latar)", "Location (background)", 3),
    MIC("Mikrofon", "Microphone", 3),
    CALL_LOG("Log panggilan", "Call log", 3),
    OVERLAY("Tampil di atas app", "Draw over apps", 2),
    USAGE("Data penggunaan", "Usage access", 2),
    CAMERA("Kamera", "Camera", 2),
    LOCATION("Lokasi", "Location", 2),
    CONTACTS("Kontak", "Contacts", 2),
    PHONE("Telepon", "Phone", 2),
    CALENDAR("Kalender", "Calendar", 1),
    SENSORS("Sensor tubuh", "Body sensors", 1),
    MEDIA("Foto & media", "Photos & media", 1),
    NEARBY("Perangkat sekitar", "Nearby devices", 1),
    ;

    val label: String get() = tr(idL, enL)
}

data class AppPerms(
    val pkg: String,
    val label: String,
    val system: Boolean,
    val sideloaded: Boolean,
    val installer: String?,
    val groups: Set<PermGroup>,
) {
    val score: Int get() = groups.sumOf { it.weight } + if (sideloaded) 2 else 0
}

object PermAudit {
    val apps = MutableStateFlow<List<AppPerms>>(emptyList())
    val loading = MutableStateFlow(false)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val runtime: Map<String, PermGroup> = buildMap {
        put(Manifest.permission.ACCESS_FINE_LOCATION, PermGroup.LOCATION)
        put(Manifest.permission.ACCESS_COARSE_LOCATION, PermGroup.LOCATION)
        put(Manifest.permission.ACCESS_BACKGROUND_LOCATION, PermGroup.LOCATION_BG)
        put(Manifest.permission.CAMERA, PermGroup.CAMERA)
        put(Manifest.permission.RECORD_AUDIO, PermGroup.MIC)
        put(Manifest.permission.READ_CONTACTS, PermGroup.CONTACTS)
        put(Manifest.permission.WRITE_CONTACTS, PermGroup.CONTACTS)
        put(Manifest.permission.READ_SMS, PermGroup.SMS)
        put(Manifest.permission.SEND_SMS, PermGroup.SMS)
        put(Manifest.permission.RECEIVE_SMS, PermGroup.SMS)
        put(Manifest.permission.READ_CALL_LOG, PermGroup.CALL_LOG)
        put(Manifest.permission.WRITE_CALL_LOG, PermGroup.CALL_LOG)
        put(Manifest.permission.READ_PHONE_STATE, PermGroup.PHONE)
        put(Manifest.permission.CALL_PHONE, PermGroup.PHONE)
        put(Manifest.permission.READ_CALENDAR, PermGroup.CALENDAR)
        put(Manifest.permission.WRITE_CALENDAR, PermGroup.CALENDAR)
        put(Manifest.permission.BODY_SENSORS, PermGroup.SENSORS)
        put(Manifest.permission.READ_EXTERNAL_STORAGE, PermGroup.MEDIA)
        put("android.permission.READ_MEDIA_IMAGES", PermGroup.MEDIA)
        put("android.permission.READ_MEDIA_VIDEO", PermGroup.MEDIA)
        put("android.permission.READ_MEDIA_AUDIO", PermGroup.MEDIA)
        put("android.permission.BLUETOOTH_SCAN", PermGroup.NEARBY)
        put("android.permission.BLUETOOTH_CONNECT", PermGroup.NEARBY)
        put("android.permission.NEARBY_WIFI_DEVICES", PermGroup.NEARBY)
        put("android.permission.UWB_RANGING", PermGroup.NEARBY)
    }

    private val trustedInstallers = setOf(
        "com.android.vending", "com.sec.android.app.samsungapps", "com.samsung.android.app.updatecenter",
        "com.google.android.feedback", "com.amazon.venezia", "com.huawei.appmarket",
    )

    fun load(ctx: Context) {
        if (loading.value) return
        val app = ctx.applicationContext
        scope.launch {
            loading.value = true
            try {
                apps.value = scan(app)
            } catch (_: Throwable) {
            } finally {
                loading.value = false
            }
        }
    }

    private fun secureList(ctx: Context, key: String): Set<String> =
        (Settings.Secure.getString(ctx.contentResolver, key) ?: "").split(':')
            .mapNotNull { it.substringBefore('/').takeIf { p -> p.isNotBlank() } }.toSet()

    @Suppress("DEPRECATION")
    private fun scan(ctx: Context): List<AppPerms> {
        val pm = ctx.packageManager
        val ops = ctx.getSystemService(AppOpsManager::class.java)
        val accessibility = secureList(ctx, "enabled_accessibility_services")
        val listeners = secureList(ctx, "enabled_notification_listeners")
        val admins = try {
            ctx.getSystemService(DevicePolicyManager::class.java).activeAdmins?.map { it.packageName }?.toSet()
        } catch (_: Throwable) { null } ?: emptySet()

        val pkgs: List<PackageInfo> = if (Build.VERSION.SDK_INT >= 33)
            pm.getInstalledPackages(PackageManager.PackageInfoFlags.of(PackageManager.GET_PERMISSIONS.toLong()))
        else pm.getInstalledPackages(PackageManager.GET_PERMISSIONS)

        fun op(name: String, ai: ApplicationInfo): Boolean = try {
            ops.unsafeCheckOpNoThrow(name, ai.uid, ai.packageName) == AppOpsManager.MODE_ALLOWED
        } catch (_: Throwable) {
            false
        }

        return pkgs.mapNotNull { pi ->
            val ai = pi.applicationInfo ?: return@mapNotNull null
            if (pi.packageName == ctx.packageName) return@mapNotNull null
            val groups = HashSet<PermGroup>()
            val req = pi.requestedPermissions
            val flags = pi.requestedPermissionsFlags
            if (req != null && flags != null) {
                for (i in req.indices) {
                    val granted = (flags[i] and PackageInfo.REQUESTED_PERMISSION_GRANTED) != 0
                    if (!granted) continue
                    runtime[req[i]]?.let { groups += it }
                }
                val reqSet = req.toSet()
                if ("android.permission.MANAGE_EXTERNAL_STORAGE" in reqSet && op("android:manage_external_storage", ai)) groups += PermGroup.ALL_FILES
                if (Manifest.permission.SYSTEM_ALERT_WINDOW in reqSet && op(AppOpsManager.OPSTR_SYSTEM_ALERT_WINDOW, ai)) groups += PermGroup.OVERLAY
                if (Manifest.permission.PACKAGE_USAGE_STATS in reqSet && op(AppOpsManager.OPSTR_GET_USAGE_STATS, ai)) groups += PermGroup.USAGE
                if (Manifest.permission.REQUEST_INSTALL_PACKAGES in reqSet && op("android:request_install_packages", ai)) groups += PermGroup.INSTALL
            }
            if (pi.packageName in accessibility) groups += PermGroup.ACCESSIBILITY
            if (pi.packageName in listeners) groups += PermGroup.NOTIF_READ
            if (pi.packageName in admins) groups += PermGroup.ADMIN

            val system = (ai.flags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP)) != 0
            val installer = try {
                if (Build.VERSION.SDK_INT >= 30) pm.getInstallSourceInfo(pi.packageName).installingPackageName
                else pm.getInstallerPackageName(pi.packageName)
            } catch (_: Throwable) { null }
            AppPerms(
                pkg = pi.packageName,
                label = ai.loadLabel(pm).toString(),
                system = system,
                sideloaded = !system && installer !in trustedInstallers,
                installer = installer,
                groups = groups,
            )
        }.sortedWith(compareByDescending<AppPerms> { it.score }.thenBy { it.label.lowercase() })
    }
}
