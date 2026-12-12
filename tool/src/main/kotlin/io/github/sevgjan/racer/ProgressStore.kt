package io.github.sevgjan.racer

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.first
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** What survives between plays: best score, the leg to continue from, the car and the settings. */
@Serializable
data class Progress(
    val best: Int = 0,
    /** Leg to continue from, or null when there's no race to continue. */
    val checkpointLeg: Int? = null,
    val checkpointScore: Int = 0,
    val car: Int = 0,
    val completed: Boolean = false,
    val sound: Boolean = true,
    /** Slide-to-steer with GAS instead of the two pedals. */
    val slide: Boolean = false,
    /** The side wheel steers. Off by default: it's the brightness control. */
    val wheelSteers: Boolean = false,
    /** The volume keys steer during a race. Off by default: they set the volume. */
    val volumeSteers: Boolean = false,
    /** Cars you can drive, one bit each: ARDESIA from the start, PASSERO after stage 2, RAZZO after stage 3. */
    val unlocked: Int = 1,
)

class ProgressStore(private val dataStore: DataStore<Preferences>) {
    suspend fun load(): Progress = dataStore.data.first()[KEY]
        ?.let { runCatching { json.decodeFromString(Progress.serializer(), it) }.getOrNull() } ?: Progress()

    suspend fun save(progress: Progress) {
        dataStore.edit { it[KEY] = json.encodeToString(Progress.serializer(), progress) }
    }

    private companion object {
        val KEY = stringPreferencesKey("progress")
        val json = Json { ignoreUnknownKeys = true }
    }
}
