package org.freeperiod.app.data

import android.content.Context
import androidx.datastore.preferences.preferencesDataStore

// The file stays files/datastore/device_settings.preferences_pb, so installed apps keep their settings.
private val Context.deviceSettings by preferencesDataStore(name = "device_settings")

fun SettingsStore(context: Context): SettingsStore = SettingsStore(context.applicationContext.deviceSettings)
