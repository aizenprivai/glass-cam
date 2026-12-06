package io.github.aizenprivai.glasscam.settings

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import io.github.aizenprivai.glasscam.model.CameraUiState
import io.github.aizenprivai.glasscam.model.GlassSettings
import io.github.aizenprivai.glasscam.model.TopItem
import kotlinx.coroutines.flow.first

private val Context.dataStore by preferencesDataStore(name = "glass_cam_settings")

/** Persists the user's choices between launches (DataStore preferences). */
class SettingsStore(private val context: Context) {
    private object Keys {
        val flash = stringPreferencesKey("flash")
        val live = booleanPreferencesKey("live")
        val hdr = booleanPreferencesKey("hdr")
        val aspect = stringPreferencesKey("aspect")
        val timer = stringPreferencesKey("timer")
        val filter = stringPreferencesKey("filter")
        val guides = booleanPreferencesKey("guides")
        val watermark = booleanPreferencesKey("watermark")
        val stabilization = booleanPreferencesKey("stabilization")
        val resolution = stringPreferencesKey("resolution")
        val frameRate = stringPreferencesKey("frame_rate")
        val lutName = stringPreferencesKey("lut_name")
        val lutEnabled = booleanPreferencesKey("lut_enabled")
        val fakeLog = booleanPreferencesKey("fake_log")
        val shortcuts = stringPreferencesKey("photo_shortcuts")
        val glassBlur = floatPreferencesKey("glass_blur")
        val glassTint = floatPreferencesKey("glass_tint")
        val glassLens = booleanPreferencesKey("glass_lens")
        val haptics = booleanPreferencesKey("haptics")
        val mirror = booleanPreferencesKey("mirror_front")
        val aperture = floatPreferencesKey("aperture")
        val hdrVideo = booleanPreferencesKey("hdr_video")
        val level = booleanPreferencesKey("level")
        val volumeShutter = booleanPreferencesKey("volume_shutter")
        val zebra = booleanPreferencesKey("zebra")
        val peaking = booleanPreferencesKey("peaking")
    }

    /** Applies the saved settings on top of [defaults]. */
    suspend fun load(defaults: CameraUiState): CameraUiState {
        val p = context.dataStore.data.first()
        return defaults.copy(
            flash = p.enum(Keys.flash, defaults.flash),
            live = p[Keys.live] ?: defaults.live,
            hdr = p[Keys.hdr] ?: defaults.hdr,
            aspect = p.enum(Keys.aspect, defaults.aspect),
            timer = p.enum(Keys.timer, defaults.timer),
            filter = p.enum(Keys.filter, defaults.filter),
            guides = p[Keys.guides] ?: defaults.guides,
            watermark = p[Keys.watermark] ?: defaults.watermark,
            stabilization = p[Keys.stabilization] ?: defaults.stabilization,
            resolution = p.enum(Keys.resolution, defaults.resolution),
            frameRate = p.enum(Keys.frameRate, defaults.frameRate),
            lutName = p[Keys.lutName] ?: defaults.lutName,
            lutEnabled = p[Keys.lutEnabled] ?: defaults.lutEnabled,
            fakeLog = p[Keys.fakeLog] ?: defaults.fakeLog,
            photoShortcuts = p[Keys.shortcuts]?.split(',')?.mapNotNull { name ->
                TopItem.entries.firstOrNull { it.name == name }
            }?.takeIf { it.isNotEmpty() } ?: defaults.photoShortcuts,
            glass = GlassSettings(
                blur = p[Keys.glassBlur] ?: defaults.glass.blur,
                tint = p[Keys.glassTint] ?: defaults.glass.tint,
                lens = p[Keys.glassLens] ?: defaults.glass.lens,
            ),
            haptics = p[Keys.haptics] ?: defaults.haptics,
            mirrorFront = p[Keys.mirror] ?: defaults.mirrorFront,
            aperture = p[Keys.aperture] ?: defaults.aperture,
            hdrVideo = p[Keys.hdrVideo] ?: defaults.hdrVideo,
            level = p[Keys.level] ?: defaults.level,
            volumeShutter = p[Keys.volumeShutter] ?: defaults.volumeShutter,
            zebra = p[Keys.zebra] ?: defaults.zebra,
            peaking = p[Keys.peaking] ?: defaults.peaking,
        )
    }

    suspend fun save(s: CameraUiState) {
        context.dataStore.edit { p ->
            p[Keys.flash] = s.flash.name
            p[Keys.live] = s.live
            p[Keys.hdr] = s.hdr
            p[Keys.aspect] = s.aspect.name
            p[Keys.timer] = s.timer.name
            p[Keys.filter] = s.filter.name
            p[Keys.guides] = s.guides
            p[Keys.watermark] = s.watermark
            p[Keys.stabilization] = s.stabilization
            p[Keys.resolution] = s.resolution.name
            p[Keys.frameRate] = s.frameRate.name
            if (s.lutName != null) p[Keys.lutName] = s.lutName else p.remove(Keys.lutName)
            p[Keys.lutEnabled] = s.lutEnabled
            p[Keys.fakeLog] = s.fakeLog
            p[Keys.shortcuts] = s.photoShortcuts.joinToString(",") { it.name }
            p[Keys.glassBlur] = s.glass.blur
            p[Keys.glassTint] = s.glass.tint
            p[Keys.glassLens] = s.glass.lens
            p[Keys.haptics] = s.haptics
            p[Keys.mirror] = s.mirrorFront
            p[Keys.aperture] = s.aperture
            p[Keys.hdrVideo] = s.hdrVideo
            p[Keys.level] = s.level
            p[Keys.volumeShutter] = s.volumeShutter
            p[Keys.zebra] = s.zebra
            p[Keys.peaking] = s.peaking
        }
    }

    private inline fun <reified E : Enum<E>> Preferences.enum(key: Preferences.Key<String>, default: E): E =
        this[key]?.let { name -> enumValues<E>().firstOrNull { it.name == name } } ?: default

}
