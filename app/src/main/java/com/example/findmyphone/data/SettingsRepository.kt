package com.example.findmyphone.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.security.MessageDigest
import java.security.SecureRandom
import javax.inject.Inject
import javax.inject.Singleton

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

enum class ThemeMode {
    SYSTEM, LIGHT, DARK
}

data class AppSettings(
    val alarmKeyword: String = "ASAD",
    val locateKeyword: String = "FINDME",
    val contacts: List<String> = emptyList(),
    val maxVolumeEnabled: Boolean = true,
    val overrideDndEnabled: Boolean = true,
    val vibrateOnAlarm: Boolean = true,
    val protectionEnabled: Boolean = true,
    val blockQuickSettingsOnLock: Boolean = true,
    val blockPowerMenuOnLock: Boolean = true,
    val powerMenuBlockAlways: Boolean = false,
    val alarmOnTamper: Boolean = false,
    val tamperAlertSms: Boolean = false,
    val hasSecurityPin: Boolean = false,
    val requirePinToStopAlarm: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.SYSTEM
)

@Singleton
class SettingsRepository @Inject constructor(
    @field:ApplicationContext private val context: Context,
    private val gson: Gson
) {
    private object Keys {
        val alarmKeyword = stringPreferencesKey("alarm_keyword")
        val locateKeyword = stringPreferencesKey("locate_keyword")
        val contacts = stringPreferencesKey("contacts_json")
        val maxVolumeEnabled = booleanPreferencesKey("max_volume_enabled")
        val overrideDndEnabled = booleanPreferencesKey("override_dnd_enabled")
        val vibrateOnAlarm = booleanPreferencesKey("vibrate_on_alarm")
        val protectionEnabled = booleanPreferencesKey("protection_enabled")
        val blockQuickSettingsOnLock = booleanPreferencesKey("block_qs_on_lock")
        val blockPowerMenuOnLock = booleanPreferencesKey("block_power_menu_on_lock")
        val powerMenuBlockAlways = booleanPreferencesKey("power_menu_block_always")
        val alarmOnTamper = booleanPreferencesKey("alarm_on_tamper")
        val tamperAlertSms = booleanPreferencesKey("tamper_alert_sms")
        val securityPinHash = stringPreferencesKey("security_pin_hash")
        val securityPinSalt = stringPreferencesKey("security_pin_salt")
        val requirePinToStopAlarm = booleanPreferencesKey("require_pin_to_stop_alarm")
        val themeMode = stringPreferencesKey("theme_mode")
    }

    val settings: Flow<AppSettings> = context.dataStore.data.map { prefs ->
        val rawAlarm = prefs[Keys.alarmKeyword]?.trim().orEmpty()
        val rawLocate = prefs[Keys.locateKeyword]?.trim().orEmpty()
        val contactsList = parseContacts(prefs[Keys.contacts])
        val theme = prefs[Keys.themeMode]?.let {
            runCatching { ThemeMode.valueOf(it) }.getOrNull()
        } ?: ThemeMode.SYSTEM

        AppSettings(
            alarmKeyword = rawAlarm.ifEmpty { "ASAD" },
            locateKeyword = rawLocate.ifEmpty { "FINDME" },
            contacts = contactsList,
            maxVolumeEnabled = prefs[Keys.maxVolumeEnabled] ?: true,
            overrideDndEnabled = prefs[Keys.overrideDndEnabled] ?: true,
            vibrateOnAlarm = prefs[Keys.vibrateOnAlarm] ?: true,
            protectionEnabled = prefs[Keys.protectionEnabled] ?: true,
            blockQuickSettingsOnLock = prefs[Keys.blockQuickSettingsOnLock] ?: true,
            blockPowerMenuOnLock = prefs[Keys.blockPowerMenuOnLock] ?: true,
            powerMenuBlockAlways = prefs[Keys.powerMenuBlockAlways] ?: false,
            alarmOnTamper = prefs[Keys.alarmOnTamper] ?: false,
            tamperAlertSms = prefs[Keys.tamperAlertSms] ?: false,
            hasSecurityPin = !prefs[Keys.securityPinHash].isNullOrEmpty(),
            requirePinToStopAlarm = prefs[Keys.requirePinToStopAlarm] ?: false,
            themeMode = theme
        )
    }

    val alarmKeyword: Flow<String> = settings.map { it.alarmKeyword }
    val locateKeyword: Flow<String> = settings.map { it.locateKeyword }
    val contacts: Flow<List<String>> = settings.map { it.contacts }

    private fun parseContacts(json: String?): List<String> {
        if (json.isNullOrBlank()) return emptyList()
        return runCatching {
            val type = object : TypeToken<List<String>>() {}.type
            gson.fromJson<List<String>>(json, type) ?: emptyList()
        }.getOrDefault(emptyList())
    }

    suspend fun setAlarmKeyword(keyword: String) {
        val sanitized = keyword.trim().uppercase()
        if (sanitized.length < 2) return
        context.dataStore.edit { it[Keys.alarmKeyword] = sanitized }
    }

    suspend fun setLocateKeyword(keyword: String) {
        val sanitized = keyword.trim().uppercase()
        if (sanitized.length < 2) return
        context.dataStore.edit { it[Keys.locateKeyword] = sanitized }
    }

    suspend fun addContact(phoneNumber: String) {
        val normalized = normalizePhone(phoneNumber)
        if (normalized.isEmpty()) return
        context.dataStore.edit { prefs ->
            val currentContacts = parseContacts(prefs[Keys.contacts]).toMutableList()
            if (currentContacts.none { normalizePhone(it) == normalized }) {
                currentContacts.add(normalized)
                prefs[Keys.contacts] = gson.toJson(currentContacts)
            }
        }
    }

    suspend fun removeContact(phoneNumber: String) {
        context.dataStore.edit { prefs ->
            val currentContacts = parseContacts(prefs[Keys.contacts]).toMutableList()
            currentContacts.removeAll { it == phoneNumber }
            prefs[Keys.contacts] = gson.toJson(currentContacts)
        }
    }

    suspend fun setMaxVolumeEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.maxVolumeEnabled] = enabled }
    }

    suspend fun setOverrideDndEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.overrideDndEnabled] = enabled }
    }

    suspend fun setVibrateOnAlarm(enabled: Boolean) {
        context.dataStore.edit { it[Keys.vibrateOnAlarm] = enabled }
    }

    suspend fun setProtectionEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.protectionEnabled] = enabled }
    }

    suspend fun setBlockQuickSettingsOnLock(enabled: Boolean) {
        context.dataStore.edit { it[Keys.blockQuickSettingsOnLock] = enabled }
    }

    suspend fun setBlockPowerMenuOnLock(enabled: Boolean) {
        context.dataStore.edit { it[Keys.blockPowerMenuOnLock] = enabled }
    }

    suspend fun setPowerMenuBlockAlways(enabled: Boolean) {
        context.dataStore.edit { it[Keys.powerMenuBlockAlways] = enabled }
    }

    suspend fun setAlarmOnTamper(enabled: Boolean) {
        context.dataStore.edit { it[Keys.alarmOnTamper] = enabled }
    }

    suspend fun setTamperAlertSms(enabled: Boolean) {
        context.dataStore.edit { it[Keys.tamperAlertSms] = enabled }
    }

    suspend fun setRequirePinToStopAlarm(enabled: Boolean) {
        context.dataStore.edit { it[Keys.requirePinToStopAlarm] = enabled }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[Keys.themeMode] = mode.name }
    }

    suspend fun setSecurityPin(pin: String) {
        val cleanPin = pin.trim()
        require(cleanPin.length in 4..8 && cleanPin.all { it.isDigit() }) {
            "PIN must be 4 to 8 digits"
        }
        val salt = ByteArray(16).apply { SecureRandom().nextBytes(this) }
            .joinToString("") { "%02x".format(it) }
        val hash = sha256("$salt:$cleanPin")
        context.dataStore.edit { prefs ->
            prefs[Keys.securityPinSalt] = salt
            prefs[Keys.securityPinHash] = hash
        }
    }

    suspend fun verifySecurityPin(pin: String): Boolean {
        val prefs = context.dataStore.data.first()
        val storedHash = prefs[Keys.securityPinHash] ?: return true
        val salt = prefs[Keys.securityPinSalt] ?: return false
        return sha256("$salt:${pin.trim()}") == storedHash
    }

    suspend fun clearSecurityPin() {
        context.dataStore.edit { prefs ->
            prefs.remove(Keys.securityPinHash)
            prefs.remove(Keys.securityPinSalt)
            prefs[Keys.requirePinToStopAlarm] = false
        }
    }

    companion object {
        fun normalizePhone(raw: String): String {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return ""
            val hasPlus = trimmed.startsWith("+")
            val digits = trimmed.filter { it.isDigit() }
            if (digits.length < 7) return ""
            return if (hasPlus) "+$digits" else digits
        }

        private fun sha256(input: String): String {
            val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
            return digest.joinToString("") { "%02x".format(it) }
        }
    }
}
