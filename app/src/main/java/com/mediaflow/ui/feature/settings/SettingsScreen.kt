package com.mediaflow.ui.feature.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mediaflow.data.cache.CacheDataSource
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

// ── ViewModel ─────────────────────────────────────────────────────────────────

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) : ViewModel() {

    val audioCacheLimitBytes: StateFlow<Long> = dataStore.data.map { prefs ->
        prefs[AUDIO_CACHE_KEY] ?: CacheDataSource.DEFAULT_AUDIO_LIMIT_BYTES
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CacheDataSource.DEFAULT_AUDIO_LIMIT_BYTES)

    val videoCacheLimitBytes: StateFlow<Long> = dataStore.data.map { prefs ->
        prefs[VIDEO_CACHE_KEY] ?: CacheDataSource.DEFAULT_VIDEO_LIMIT_BYTES
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CacheDataSource.DEFAULT_VIDEO_LIMIT_BYTES)

    fun setAudioCacheLimit(bytes: Long) = viewModelScope.launch {
        dataStore.edit { it[AUDIO_CACHE_KEY] = bytes }
    }

    fun setVideoCacheLimit(bytes: Long) = viewModelScope.launch {
        dataStore.edit { it[VIDEO_CACHE_KEY] = bytes }
    }

    companion object {
        val AUDIO_CACHE_KEY = longPreferencesKey("audio_cache_limit_bytes")
        val VIDEO_CACHE_KEY = longPreferencesKey("video_cache_limit_bytes")
    }
}

// ── Screen ────────────────────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onNavigateUp: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val audioLimit by viewModel.audioCacheLimitBytes.collectAsState()
    val videoLimit by viewModel.videoCacheLimitBytes.collectAsState()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Ajustes") },
                navigationIcon = {
                    IconButton(onClick = onNavigateUp) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver")
                    }
                },
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState()),
        ) {
            VideoCacheSettingsSection(
                audioLimitBytes  = audioLimit,
                videoLimitBytes  = videoLimit,
                onAudioLimitChange = viewModel::setAudioCacheLimit,
                onVideoLimitChange = viewModel::setVideoCacheLimit,
            )
        }
    }
}

// ── VideoCacheSettingsSection ─────────────────────────────────────────────────

@Composable
fun VideoCacheSettingsSection(
    audioLimitBytes: Long,
    videoLimitBytes: Long,
    onAudioLimitChange: (Long) -> Unit,
    onVideoLimitChange: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.padding(horizontal = 16.dp)) {
        Spacer(Modifier.height(16.dp))
        Text("Caché", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(12.dp))

        CacheLimitRow(
            label        = "Caché de audio",
            currentBytes = audioLimitBytes,
            minBytes     = 104_857_600L,   // 100 MB
            maxBytes     = 2_147_483_648L, // 2 GB
            onValueChange = onAudioLimitChange,
        )

        Spacer(Modifier.height(8.dp))
        HorizontalDivider()
        Spacer(Modifier.height(8.dp))

        CacheLimitRow(
            label        = "Caché de video",
            currentBytes = videoLimitBytes,
            minBytes     = 524_288_000L,    // 500 MB
            maxBytes     = 10_737_418_240L, // 10 GB
            onValueChange = onVideoLimitChange,
        )
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun CacheLimitRow(
    label: String,
    currentBytes: Long,
    minBytes: Long,
    maxBytes: Long,
    onValueChange: (Long) -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = currentBytes.toMbString(),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Slider(
            value         = currentBytes.toFloat(),
            onValueChange = { onValueChange(it.toLong()) },
            valueRange    = minBytes.toFloat()..maxBytes.toFloat(),
            modifier      = Modifier.fillMaxWidth(),
        )
    }
}

private fun Long.toMbString(): String {
    val gb = this.toDouble() / (1024 * 1024 * 1024)
    val mb = this.toDouble() / (1024 * 1024)
    return if (gb >= 1.0) "%.1f GB".format(gb) else "%.0f MB".format(mb)
}
