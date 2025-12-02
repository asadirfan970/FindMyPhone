package com.example.findmyphone.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

@Singleton
class SettingsRepository @Inject constructor(
    @field:ApplicationContext private val context: Context,
    private val gson: Gson
) {
    private val alarmKeywordKey = stringPreferencesKey("alarm_keyword")
    private val locateKeywordKey = stringPreferencesKey("locate_keyword")
    private val contactsKey = stringPreferencesKey("contacts_json")

    val alarmKeyword: Flow<String> = context.dataStore.data.map { preferences ->
        preferences[alarmKeywordKey] ?: "ASAD"
    }

    val locateKeyword: Flow<String> = context.dataStore.data.map { preferences ->
        preferences[locateKeywordKey] ?: "FINDME"
    }

    val contacts: Flow<List<String>> = context.dataStore.data.map { preferences ->
        val json = preferences[contactsKey] ?: "[]"
        val type = object : TypeToken<List<String>>() {}.type
        gson.fromJson(json, type) ?: emptyList()
    }

    suspend fun setAlarmKeyword(keyword: String) {
        context.dataStore.edit { preferences ->
            preferences[alarmKeywordKey] = keyword
        }
    }

    suspend fun setLocateKeyword(keyword: String) {
        context.dataStore.edit { preferences ->
            preferences[locateKeywordKey] = keyword
        }
    }

    suspend fun addContact(phoneNumber: String) {
        context.dataStore.edit { preferences ->
            val json = preferences[contactsKey] ?: "[]"
            val type = object : TypeToken<List<String>>() {}.type
            val currentContacts: MutableList<String> = gson.fromJson(json, type) ?: mutableListOf()
            if (!currentContacts.contains(phoneNumber)) {
                currentContacts.add(phoneNumber)
                preferences[contactsKey] = gson.toJson(currentContacts)
            }
        }
    }

    suspend fun removeContact(phoneNumber: String) {
        context.dataStore.edit { preferences ->
            val json = preferences[contactsKey] ?: "[]"
            val type = object : TypeToken<List<String>>() {}.type
            val currentContacts: MutableList<String> = gson.fromJson(json, type) ?: mutableListOf()
            currentContacts.remove(phoneNumber)
            preferences[contactsKey] = gson.toJson(currentContacts)
        }
    }
}
