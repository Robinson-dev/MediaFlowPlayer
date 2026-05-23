package com.mediaflow.ui.feature.radio

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.mediaflow.domain.model.RadioStation
import com.mediaflow.ui.components.RadioStationCard

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RadioScreen(
    onNavigateUp: (() -> Unit)? = null,
    viewModel: RadioViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()
    val favorites by viewModel.favorites.collectAsState()
    val favoriteIds = remember(favorites) { favorites.map { it.id }.toSet() }

    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("Buscar", "Género", "Favoritos")

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Radio") },
                navigationIcon = {
                    if (onNavigateUp != null) {
                        IconButton(onClick = onNavigateUp) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver")
                        }
                    }
                },
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues),
        ) {
            TabRow(selectedTabIndex = selectedTab) {
                tabs.forEachIndexed { index, title ->
                    Tab(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        text = { Text(title) },
                    )
                }
            }

            when (selectedTab) {
                0 -> SearchTab(
                    uiState = uiState,
                    favoriteIds = favoriteIds,
                    onQueryChange = viewModel::search,
                    onPlay = viewModel::play,
                    onToggleFavorite = viewModel::toggleFavorite,
                    onRetry = { viewModel.search(uiState.searchQuery) },
                )
                1 -> GenreTab(
                    uiState = uiState,
                    favoriteIds = favoriteIds,
                    onTagSelected = viewModel::loadByTag,
                    onPlay = viewModel::play,
                    onToggleFavorite = viewModel::toggleFavorite,
                )
                2 -> FavoritesTab(
                    favorites = favorites,
                    onPlay = viewModel::play,
                    onToggleFavorite = viewModel::toggleFavorite,
                )
            }
        }
    }
}

// ── Tab: Buscar ───────────────────────────────────────────────────────────────

@Composable
private fun SearchTab(
    uiState: RadioUiState,
    favoriteIds: Set<String>,
    onQueryChange: (String) -> Unit,
    onPlay: (RadioStation) -> Unit,
    onToggleFavorite: (RadioStation) -> Unit,
    onRetry: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = uiState.searchQuery,
            onValueChange = onQueryChange,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            placeholder = { Text("Buscar emisora…") },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            singleLine = true,
        )

        when {
            uiState.isSearchLoading -> Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) { CircularProgressIndicator() }

            uiState.error != null -> ErrorState(message = uiState.error, onRetry = onRetry)

            uiState.searchQuery.isBlank() -> PresetsSection(
                presets = uiState.nationalPresets,
                favoriteIds = favoriteIds,
                onPlay = onPlay,
                onToggleFavorite = onToggleFavorite,
            )

            uiState.searchResults.isEmpty() -> EmptyState("No se encontraron emisoras para \"${uiState.searchQuery}\"")

            else -> StationList(
                stations = uiState.searchResults,
                favoriteIds = favoriteIds,
                onPlay = onPlay,
                onToggleFavorite = onToggleFavorite,
            )
        }
    }
}

@Composable
private fun PresetsSection(
    presets: List<RadioStation>,
    favoriteIds: Set<String>,
    onPlay: (RadioStation) -> Unit,
    onToggleFavorite: (RadioStation) -> Unit,
) {
    LazyColumn(modifier = Modifier.fillMaxSize()) {
        item {
            Text(
                text = "Radios Chile",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
        }
        items(presets, key = { it.id }) { station ->
            RadioStationCard(
                station = station,
                isFavorite = station.id in favoriteIds,
                onClick = { onPlay(station) },
                onToggleFavorite = { onToggleFavorite(station) },
            )
        }
    }
}

// ── Tab: Género ───────────────────────────────────────────────────────────────

@Composable
private fun GenreTab(
    uiState: RadioUiState,
    favoriteIds: Set<String>,
    onTagSelected: (String) -> Unit,
    onPlay: (RadioStation) -> Unit,
    onToggleFavorite: (RadioStation) -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        if (uiState.popularTags.isNotEmpty()) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(uiState.popularTags) { tag ->
                    FilterChip(
                        selected = uiState.selectedTag == tag,
                        onClick = { onTagSelected(tag) },
                        label = { Text(tag) },
                    )
                }
            }
        }

        when {
            uiState.isGenreLoading -> Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) { CircularProgressIndicator() }

            uiState.selectedTag == null -> EmptyState("Selecciona un género para explorar emisoras")

            uiState.genreResults.isEmpty() -> EmptyState("No hay emisoras para «${uiState.selectedTag}»")

            else -> StationList(
                stations = uiState.genreResults,
                favoriteIds = favoriteIds,
                onPlay = onPlay,
                onToggleFavorite = onToggleFavorite,
            )
        }
    }
}

// ── Tab: Favoritos ────────────────────────────────────────────────────────────

@Composable
private fun FavoritesTab(
    favorites: List<RadioStation>,
    onPlay: (RadioStation) -> Unit,
    onToggleFavorite: (RadioStation) -> Unit,
) {
    if (favorites.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(
                    imageVector = Icons.Filled.FavoriteBorder,
                    contentDescription = null,
                    modifier = Modifier.size(56.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    text = "Toca ♡ en una emisora para guardarla",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    } else {
        LazyColumn(modifier = Modifier.fillMaxSize()) {
            items(favorites, key = { it.id }) { station ->
                RadioStationCard(
                    station = station,
                    isFavorite = true,
                    onClick = { onPlay(station) },
                    onToggleFavorite = { onToggleFavorite(station) },
                )
            }
        }
    }
}

// ── Compartidos ───────────────────────────────────────────────────────────────

@Composable
private fun StationList(
    stations: List<RadioStation>,
    favoriteIds: Set<String>,
    onPlay: (RadioStation) -> Unit,
    onToggleFavorite: (RadioStation) -> Unit,
) {
    LazyColumn(modifier = Modifier.fillMaxSize()) {
        items(stations, key = { it.id }) { station ->
            RadioStationCard(
                station = station,
                isFavorite = station.id in favoriteIds,
                onClick = { onPlay(station) },
                onToggleFavorite = { onToggleFavorite(station) },
            )
        }
    }
}

@Composable
private fun EmptyState(message: String) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ErrorState(message: String, onRetry: () -> Unit) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
            )
            Spacer(Modifier.height(8.dp))
            TextButton(onClick = onRetry) { Text("Reintentar") }
        }
    }
}
