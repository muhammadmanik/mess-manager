package com.example.update

import android.content.Context
import android.content.SharedPreferences

class AppUpdatePreferences(
    private val prefs: SharedPreferences
) {
    constructor(context: Context) : this(
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    )

    fun getLastCheckTimestampMillis(): Long = prefs.getLong(KEY_LAST_CHECK_AT, 0L)

    fun wasLastCheckSuccessful(): Boolean = prefs.getBoolean(KEY_LAST_CHECK_SUCCEEDED, false)

    fun shouldAutoCheck(
        nowMillis: Long = System.currentTimeMillis(),
        intervalMillis: Long = AppUpdateConfig.DEFAULT_CHECK_INTERVAL_MILLIS
    ): Boolean {
        val lastAt = getLastCheckTimestampMillis()
        if (lastAt <= 0L) return true
        if (!wasLastCheckSuccessful()) return true
        return (nowMillis - lastAt) >= intervalMillis
    }

    fun recordCheckSuccess(nowMillis: Long = System.currentTimeMillis()) {
        prefs.edit()
            .putLong(KEY_LAST_CHECK_AT, nowMillis)
            .putBoolean(KEY_LAST_CHECK_SUCCEEDED, true)
            .apply()
    }

    fun recordCheckFailure(nowMillis: Long = System.currentTimeMillis()) {
        prefs.edit()
            .putLong(KEY_LAST_CHECK_AT, nowMillis)
            .putBoolean(KEY_LAST_CHECK_SUCCEEDED, false)
            .apply()
    }

    fun getDismissedOptionalVersionCode(): Long? {
        val value = prefs.getLong(KEY_DISMISSED_OPTIONAL_VERSION, -1L)
        return value.takeIf { it > 0L }
    }

    fun setDismissedOptionalVersionCode(versionCode: Long) {
        prefs.edit().putLong(KEY_DISMISSED_OPTIONAL_VERSION, versionCode).apply()
    }

    fun saveLatestValidMetadata(info: AppUpdateInfo) {
        prefs.edit()
            .putString(KEY_CACHED_METADATA_JSON, info.toJsonString())
            .apply()
    }

    fun getCachedLatestMetadata(): AppUpdateInfo? {
        val raw = prefs.getString(KEY_CACHED_METADATA_JSON, null) ?: return null
        return UpdateMetadataParser.parse(raw).getOrNull()
    }

    fun saveMandatoryPolicy(info: AppUpdateInfo) {
        prefs.edit()
            .putLong(KEY_MANDATORY_REQUIRED_VERSION, info.versionCode)
            .putLong(KEY_MANDATORY_MIN_SUPPORTED, info.minimumSupportedVersion)
            .putBoolean(KEY_MANDATORY_FORCE_UPDATE, info.forceUpdate)
            .putString(KEY_MANDATORY_METADATA_JSON, info.toJsonString())
            .apply()
    }

    fun getCachedMandatoryPolicy(): CachedMandatoryPolicy? {
        val reqVersion = prefs.getLong(KEY_MANDATORY_REQUIRED_VERSION, -1L)
        val rawJson = prefs.getString(KEY_MANDATORY_METADATA_JSON, null) ?: return null
        if (reqVersion <= 0L) return null
        val parsed = UpdateMetadataParser.parse(rawJson).getOrNull() ?: return null
        return CachedMandatoryPolicy(
            requiredVersionCode = reqVersion,
            minimumSupportedVersion = prefs.getLong(KEY_MANDATORY_MIN_SUPPORTED, parsed.minimumSupportedVersion),
            forceUpdate = prefs.getBoolean(KEY_MANDATORY_FORCE_UPDATE, parsed.forceUpdate),
            metadata = parsed
        )
    }

    fun clearMandatoryPolicy() {
        prefs.edit()
            .remove(KEY_MANDATORY_REQUIRED_VERSION)
            .remove(KEY_MANDATORY_MIN_SUPPORTED)
            .remove(KEY_MANDATORY_FORCE_UPDATE)
            .remove(KEY_MANDATORY_METADATA_JSON)
            .apply()
    }

    companion object {
        private const val PREFS_NAME = "mess_app_update_prefs"
        private const val KEY_LAST_CHECK_AT = "last_check_at"
        private const val KEY_LAST_CHECK_SUCCEEDED = "last_check_succeeded"
        private const val KEY_DISMISSED_OPTIONAL_VERSION = "dismissed_optional_version"
        private const val KEY_CACHED_METADATA_JSON = "cached_metadata_json"
        private const val KEY_MANDATORY_REQUIRED_VERSION = "mandatory_required_version"
        private const val KEY_MANDATORY_MIN_SUPPORTED = "mandatory_min_supported"
        private const val KEY_MANDATORY_FORCE_UPDATE = "mandatory_force_update"
        private const val KEY_MANDATORY_METADATA_JSON = "mandatory_metadata_json"
    }
}
