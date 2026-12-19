package com.supertv.mobile.update

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.supertv.mobile.BuildConfig
import com.supertv.mobile.Repository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.Call
import okhttp3.Request
import java.io.File
import java.security.MessageDigest

object AppUpdater {
    const val AUTHORITY_SUFFIX = ".updates"

    private const val PREFS = "supertv_updater"
    private const val KEY_LAST_CHECK = "last_check_ms"
    private const val KEY_SKIPPED_CODE = "skipped_version_code"
    private const val KEY_PROMPT_ENABLED = "prompt_enabled"
    private const val KEY_PENDING_CODE = "pending_install_code"
    private const val KEY_PENDING_NAME = "pending_install_name"
    private const val KEY_PENDING_NOTES = "pending_install_notes"

    private const val CHECK_INTERVAL_MS = 6 * 60 * 60 * 1000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state.asStateFlow()

    private val _dialogVisible = MutableStateFlow(false)
    val dialogVisible: StateFlow<Boolean> = _dialogVisible.asStateFlow()

    private var appContext: Context? = null
    private var checkJob: Job? = null
    private var downloadJob: Job? = null
    private var activeCall: Call? = null

    fun init(context: Context) {
        if (appContext == null) {
            appContext = context.applicationContext
            settleInstalledUpdate()
        }
    }

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun settleInstalledUpdate() {
        val ctx = appContext ?: return
        val p = prefs(ctx)
        val pendingCode = p.getInt(KEY_PENDING_CODE, 0)
        if (pendingCode <= 0) return
        if (BuildConfig.VERSION_CODE >= pendingCode) {
            val name = p.getString(KEY_PENDING_NAME, "") ?: ""
            val notes = parseChangelog(p.getString(KEY_PENDING_NOTES, "") ?: "")
            p.edit().remove(KEY_PENDING_CODE).remove(KEY_PENDING_NAME).remove(KEY_PENDING_NOTES).apply()
            _state.value = UpdateState.Installed(name.ifEmpty { BuildConfig.VERSION_NAME }, notes)
            _dialogVisible.value = true
        }
    }

    fun checkOnLaunch(context: Context) {
        init(context)
        val p = prefs(context)
        if (!p.getBoolean(KEY_PROMPT_ENABLED, true)) return
        val last = p.getLong(KEY_LAST_CHECK, 0L)
        if (System.currentTimeMillis() - last < CHECK_INTERVAL_MS) return
        check(context, showDialog = false)
    }

    fun checkNow(context: Context) {
        init(context)
        check(context, showDialog = true)
    }

    private fun check(context: Context, showDialog: Boolean) {
        if (checkJob?.isActive == true) {
            if (showDialog) _dialogVisible.value = true
            return
        }
        checkJob = scope.launch {
            _state.value = UpdateState.Checking
            if (showDialog) _dialogVisible.value = true
            try {
                val info = fetchLatestInfo()
                prefs(context).edit().putLong(KEY_LAST_CHECK, System.currentTimeMillis()).apply()
                if (info == null) {
                    _state.value = UpdateState.UpToDate(BuildConfig.VERSION_NAME)
                } else {
                    _state.value = UpdateState.Available(info)
                    val skipped = prefs(context).getInt(KEY_SKIPPED_CODE, 0)
                    if (showDialog || info.versionCode != skipped) {
                        _dialogVisible.value = true
                    }
                }
            } catch (e: Exception) {
                _state.value = UpdateState.Failed(
                    "No se pudo consultar la actualización: ${e.message ?: "sin conexión"}",
                    null,
                )
                if (showDialog) _dialogVisible.value = true
            }
        }
    }

    private fun fetchLatestInfo(): UpdateInfo? {
        val url = "https://api.github.com/repos/${BuildConfig.UPDATE_REPO}/releases?per_page=20"
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "SuperTV-Android/${BuildConfig.VERSION_NAME}")
            .build()

        Repository.httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("GitHub respondió HTTP ${response.code}")
            }
            val raw = response.body?.string().orEmpty()
            val releases = JsonParser.parseString(raw).asJsonArray
            for (element in releases) {
                val release = element.asJsonObject
                if (release.bool("draft") || release.bool("prerelease")) continue

                val tag = release.string("tag_name") ?: continue
                var versionName = tag.trim().removePrefix("v").removePrefix("V")
                if (!Regex("^\\d+\\.\\d+").containsMatchIn(versionName)) continue

                val assets = release.getAsJsonArray("assets") ?: continue
                val apkAsset = assets.mapNotNull { it.asJsonObject }
                    .firstOrNull { a ->
                        val n = a.string("name").orEmpty()
                        n.endsWith(".apk", true) && (n.contains("Android", true) || n.contains("Universal", true))
                    }
                    ?: assets.mapNotNull { it.asJsonObject }
                        .firstOrNull { it.string("name")?.endsWith(".apk", true) == true }
                    ?: continue

                val metaAsset = assets.mapNotNull { it.asJsonObject }
                    .firstOrNull { it.string("name").equals("version.json", true) }

                var versionCode = toVersionCode(versionName)
                var sha256 = apkAsset.string("digest")
                    ?.takeIf { it.startsWith("sha256:", true) }?.substringAfter(':')

                if (metaAsset != null) {
                    val metaUrl = metaAsset.string("browser_download_url")
                    if (!metaUrl.isNullOrBlank()) {
                        val meta = fetchSmallJson(metaUrl)
                        if (meta != null) {
                            versionName = meta.string("versionName") ?: versionName
                            versionCode = meta.get("versionCode")
                                ?.takeIf { it.isJsonPrimitive }?.asInt ?: toVersionCode(versionName)
                            sha256 = meta.string("sha256") ?: sha256
                        }
                    }
                }

                if (versionCode <= BuildConfig.VERSION_CODE) continue

                val body = release.string("body").orEmpty()
                return UpdateInfo(
                    versionName = versionName,
                    versionCode = versionCode,
                    notes = parseChangelog(body),
                    rawNotes = body,
                    apkUrl = apkAsset.string("browser_download_url") ?: continue,
                    apkSize = apkAsset.get("size")?.takeIf { it.isJsonPrimitive }?.asLong ?: 0L,
                    sha256 = sha256,
                    releaseUrl = release.string("html_url")
                        ?: "https://github.com/${BuildConfig.UPDATE_REPO}/releases",
                    publishedAt = release.string("published_at"),
                )
            }
        }
        return null
    }

    private fun JsonObject.string(key: String): String? =
        get(key)?.takeIf { it.isJsonPrimitive }?.asString

    private fun JsonObject.bool(key: String): Boolean =
        get(key)?.takeIf { it.isJsonPrimitive }?.asBoolean ?: false

    private fun fetchSmallJson(url: String): JsonObject? = try {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "SuperTV-Android/${BuildConfig.VERSION_NAME}")
            .build()
        Repository.httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) null
            else JsonParser.parseString(response.body?.string().orEmpty()).asJsonObject
        }
    } catch (_: Exception) {
        null
    }

    fun download(context: Context) {
        val info = (_state.value as? UpdateState.Available)?.info
            ?: (_state.value as? UpdateState.Failed)?.info
            ?: return
        if (downloadJob?.isActive == true) return

        downloadJob = scope.launch {
            val dir = File(context.filesDir, "updates").apply { mkdirs() }
            val target = File(dir, "supertv-${info.versionName}.apk")
            val temp = File(dir, "supertv-${info.versionName}.apk.part")
            _state.value = UpdateState.Downloading(info, 0, 0L, info.apkSize)

            try {
                val request = Request.Builder()
                    .url(info.apkUrl)
                    .header("User-Agent", "SuperTV-Android/${BuildConfig.VERSION_NAME}")
                    .build()
                val call = Repository.httpClient.newCall(request)
                activeCall = call

                call.execute().use { response ->
                    if (!response.isSuccessful) error("HTTP ${response.code}")
                    val body = response.body ?: error("Respuesta vacía")
                    val total = body.contentLength().takeIf { it > 0 } ?: info.apkSize
                    val digest = MessageDigest.getInstance("SHA-256")
                    var lastEmit = 0L

                    body.byteStream().use { input ->
                        temp.outputStream().use { output ->
                            val buffer = ByteArray(64 * 1024)
                            var read = 0L
                            while (isActive) {
                                val n = input.read(buffer)
                                if (n < 0) break
                                output.write(buffer, 0, n)
                                digest.update(buffer, 0, n)
                                read += n
                                if (read - lastEmit >= 64 * 1024 || read == total) {
                                    lastEmit = read
                                    val progress = if (total > 0) ((read * 100) / total).toInt() else -1
                                    _state.value = UpdateState.Downloading(
                                        info,
                                        progress.coerceIn(0, 100),
                                        read,
                                        total,
                                    )
                                }
                            }
                            if (!isActive) {
                                temp.delete()
                                return@launch
                            }
                        }
                    }

                    val sha = digest.digest().joinToString("") { "%02x".format(it) }
                    if (!info.sha256.isNullOrBlank() && !sha.equals(info.sha256, ignoreCase = true)) {
                        temp.delete()
                        _state.value = UpdateState.Failed(
                            "El APK descargado no coincide con el hash esperado. Inténtalo de nuevo.",
                            info,
                        )
                        return@launch
                    }

                    if (target.exists()) target.delete()
                    if (!temp.renameTo(target)) {
                        temp.delete()
                        _state.value = UpdateState.Failed("No se pudo guardar el APK descargado.", info)
                        return@launch
                    }
                    _state.value = UpdateState.ReadyToInstall(info, target)
                }
            } catch (_: CancellationException) {
                temp.delete()
                _state.value = UpdateState.Available(info)
            } catch (e: Exception) {
                temp.delete()
                _state.value = UpdateState.Failed("No se pudo descargar: ${e.message}", info)
            } finally {
                activeCall = null
            }
        }
    }

    fun cancelDownload() {
        activeCall?.cancel()
        downloadJob?.cancel()
    }

    fun install(context: Context) {
        val (info, file) = when (val current = _state.value) {
            is UpdateState.ReadyToInstall -> current.info to current.file
            is UpdateState.NeedsPermission -> current.info to current.file
            else -> return
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            _state.value = UpdateState.NeedsPermission(info, file)
            _dialogVisible.value = true
            runCatching {
                context.startActivity(
                    Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES)
                        .setData(Uri.parse("package:${context.packageName}"))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
            return
        }

        _state.value = UpdateState.Installing(info)
        prefs(context).edit()
            .putInt(KEY_PENDING_CODE, info.versionCode)
            .putString(KEY_PENDING_NAME, info.versionName)
            .putString(KEY_PENDING_NOTES, info.rawNotes)
            .apply()

        try {
            installWithPackageInstaller(context, file, info)
        } catch (_: Exception) {
            runCatching { installWithIntent(context, file) }
                .onFailure {
                    _state.value = UpdateState.Failed(
                        "No se pudo abrir el instalador: ${it.message}",
                        info,
                    )
                }
        }
    }

    private fun installWithPackageInstaller(context: Context, file: File, info: UpdateInfo) {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        params.setAppPackageName(context.packageName)
        params.setSize(file.length())

        val sessionId = installer.createSession(params)
        installer.openSession(sessionId).use { session ->
            file.inputStream().use { input ->
                session.openWrite("base.apk", 0, file.length()).use { output ->
                    input.copyTo(output)
                    session.fsync(output)
                }
            }
            val receiverIntent = Intent(context, UpdateInstallReceiver::class.java)
                .putExtra(UpdateInstallReceiver.EXTRA_VERSION_NAME, info.versionName)
            val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
            } else {
                PendingIntent.FLAG_UPDATE_CURRENT
            }
            val pending = PendingIntent.getBroadcast(context, sessionId, receiverIntent, flags)
            session.commit(pending.intentSender)
        }
    }

    private fun installWithIntent(context: Context, file: File) {
        val uri = FileProvider.getUriForFile(context, context.packageName + AUTHORITY_SUFFIX, file)
        context.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }

    fun onInstallStatus(context: Context, status: Int, message: String?, versionName: String) {
        when (status) {
            PackageInstaller.STATUS_SUCCESS -> {
                _state.value = UpdateState.Installed(versionName, emptyList())
                _dialogVisible.value = false
            }
            PackageInstaller.STATUS_FAILURE_ABORTED -> {
                _state.value = UpdateState.Failed("Instalación cancelada.", null)
                _dialogVisible.value = true
            }
            PackageInstaller.STATUS_FAILURE,
            PackageInstaller.STATUS_FAILURE_BLOCKED,
            PackageInstaller.STATUS_FAILURE_CONFLICT,
            PackageInstaller.STATUS_FAILURE_INCOMPATIBLE,
            PackageInstaller.STATUS_FAILURE_INVALID,
            PackageInstaller.STATUS_FAILURE_STORAGE,
            -> {
                val detail = message ?: "El instalador rechazó el APK."
                val friendly = if (detail.contains("signatures do not match", true) ||
                    (detail.contains("firma", true) && detail.contains("no coincide", true))
                ) {
                    "El APK instalado está firmado con otra clave. Desinstala Super TV UNA vez, " +
                        "instala este APK y desde entonces las actualizaciones serán encima."
                } else {
                    "No se pudo instalar: $detail"
                }
                _state.value = UpdateState.Failed(friendly, null)
                _dialogVisible.value = true
            }
        }
    }

    fun dismiss() {
        _dialogVisible.value = false
    }

    fun skipVersion(context: Context, info: UpdateInfo) {
        prefs(context).edit().putInt(KEY_SKIPPED_CODE, info.versionCode).apply()
        dismiss()
    }

    fun setPromptEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_PROMPT_ENABLED, enabled).apply()
    }

    fun isPromptEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_PROMPT_ENABLED, true)

    fun openReleasePage(context: Context, url: String) {
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }
}
