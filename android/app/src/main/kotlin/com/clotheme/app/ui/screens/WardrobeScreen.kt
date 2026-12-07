package com.clotheme.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.clotheme.core.designsystem.ChampagneGold
import com.clotheme.core.designsystem.ColorSwatchDots
import com.clotheme.core.designsystem.EditorialPrimaryButton
import com.clotheme.core.designsystem.EditorialSectionHeader
import com.clotheme.core.model.ClothingCategory
import com.clotheme.core.model.ClothingItem
import com.clotheme.core.model.FashionCollection
import java.io.File

@Composable
fun WardrobeScreen(
    wardrobe: List<ClothingItem>,
    initialCategoryFilter: ClothingCategory? = null,
    onAddClothing: () -> Unit,
    onToggleFavorite: (ClothingItem) -> Unit,
    onUpdateItem: (ClothingItem) -> Unit,
    onDeleteItem: (ClothingItem) -> Unit,
    onTryOnSelectedItems: (List<ClothingItem>) -> Unit,
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember(initialCategoryFilter) { mutableStateOf(initialCategoryFilter) }
    var selectedCollection by remember { mutableStateOf<FashionCollection?>(null) }
    var favoritesOnly by remember { mutableStateOf(false) }
    var multiSelectMode by remember { mutableStateOf(false) }
    val selectedIds = remember { mutableStateListOf<String>() }
    var detailItem by remember { mutableStateOf<ClothingItem?>(null) }

    val filtered = remember(wardrobe, searchQuery, selectedCategory, selectedCollection, favoritesOnly) {
        wardrobe.filter { item ->
            val matchQuery = searchQuery.isBlank() ||
                item.itemName.contains(searchQuery, ignoreCase = true) ||
                item.brand.contains(searchQuery, ignoreCase = true) ||
                item.category.displayName.contains(searchQuery, ignoreCase = true)
            val matchCat = selectedCategory == null || item.category == selectedCategory
            val matchCol = selectedCollection == null || item.collection == selectedCollection
            val matchFav = !favoritesOnly || item.isFavorite
            matchQuery && matchCat && matchCol && matchFav
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            if (!multiSelectMode) {
                FloatingActionButton(
                    onClick = onAddClothing,
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Add clothing")
                }
            }
        },
        bottomBar = {
            if (multiSelectMode && selectedIds.isNotEmpty()) {
                Surface(
                    tonalElevation = 6.dp,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "${selectedIds.size} selected",
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.weight(1f),
                        )
                        EditorialPrimaryButton(
                            text = "Try On Outfit",
                            onClick = {
                                val chosen = wardrobe.filter { it.clothingId in selectedIds }
                                multiSelectMode = false
                                selectedIds.clear()
                                onTryOnSelectedItems(chosen)
                            },
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            EditorialSectionHeader(
                title = "Digital Wardrobe",
                subtitle = "${filtered.size} of ${wardrobe.size} items",
                action = {
                    TextButton(onClick = {
                        multiSelectMode = !multiSelectMode
                        if (!multiSelectMode) selectedIds.clear()
                    }) {
                        Text(if (multiSelectMode) "Done" else "Select Outfit")
                    }
                },
            )
            Spacer(Modifier.height(10.dp))

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search garments, brands, categories...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(10.dp))

            // Category & Favorite filter chips
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterChip(
                        selected = favoritesOnly,
                        onClick = { favoritesOnly = !favoritesOnly },
                        label = { Text("Favourites") },
                    )
                }
                item {
                    FilterChip(
                        selected = selectedCategory == null,
                        onClick = { selectedCategory = null },
                        label = { Text("All") },
                    )
                }
                items(ClothingCategory.entries) { cat ->
                    FilterChip(
                        selected = selectedCategory == cat,
                        onClick = { selectedCategory = if (selectedCategory == cat) null else cat },
                        label = { Text(cat.displayName) },
                    )
                }
            }
            Spacer(Modifier.height(6.dp))

            // Fashion Collections filter strip (Section 11)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(FashionCollection.entries) { col ->
                    FilterChip(
                        selected = selectedCollection == col,
                        onClick = { selectedCollection = if (selectedCollection == col) null else col },
                        label = { Text(col.displayName) },
                    )
                }
            }
            Spacer(Modifier.height(12.dp))

            if (filtered.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("No garments found", style = MaterialTheme.typography.titleLarge)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Tap + to import clothing photos with AI multi-item extraction.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(bottom = 84.dp),
                ) {
                    items(filtered, key = { it.clothingId }) { item ->
                        val isSelected = item.clothingId in selectedIds
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(
                                width = if (isSelected) 2.dp else 0.5.dp,
                                color = if (isSelected) ChampagneGold else MaterialTheme.colorScheme.outline,
                            ),
                            modifier = Modifier.clickable {
                                if (multiSelectMode) {
                                    if (isSelected) selectedIds.remove(item.clothingId)
                                    else selectedIds.add(item.clothingId)
                                } else {
                                    detailItem = item
                                }
                            },
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Box(modifier = Modifier.fillMaxWidth()) {
                                    AsyncImage(
                                        model = File(item.imagePath),
                                        contentDescription = item.itemName,
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(144.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(MaterialTheme.colorScheme.surfaceVariant),
                                    )
                                    if (multiSelectMode) {
                                        Icon(
                                            imageVector = Icons.Default.CheckCircle,
                                            contentDescription = null,
                                            tint = if (isSelected) ChampagneGold else MaterialTheme.colorScheme.outline,
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .padding(6.dp)
                                                .size(22.dp),
                                        )
                                    } else {
                                        IconButton(
                                            onClick = { onToggleFavorite(item) },
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .size(32.dp)
                                                .clip(CircleShape)
                                                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)),
                                        ) {
                                            Icon(
                                                imageVector = if (item.isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                                contentDescription = "Favorite",
                                                tint = if (item.isFavorite) ChampagneGold else MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(16.dp),
                                            )
                                        }
                                    }
                                }
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = item.itemName,
                                    style = MaterialTheme.typography.titleMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "${item.category.displayName} · ${item.collection.displayName}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(Modifier.height(6.dp))
                                ColorSwatchDots(hexColors = item.dominantColors)
                            }
                        }
                    }
                }
            }
        }
    }

    // Garment Detail & Edit Dialog
    detailItem?.let { item ->
        var editName by remember(item.clothingId) { mutableStateOf(item.itemName) }
        var editBrand by remember(item.clothingId) { mutableStateOf(item.brand) }
        var editCategory by remember(item.clothingId) { mutableStateOf(item.category) }

        AlertDialog(
            onDismissRequest = { detailItem = null },
            title = { Text("Garment Details") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    AsyncImage(
                        model = File(item.imagePath),
                        contentDescription = item.itemName,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(160.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                    )
                    OutlinedTextField(
                        value = editName,
                        onValueChange = { editName = it },
                        label = { Text("Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = editBrand,
                        onValueChange = { editBrand = it },
                        label = { Text("Brand (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(ClothingCategory.entries) { cat ->
                            FilterChip(
                                selected = editCategory == cat,
                                onClick = { editCategory = cat },
                                label = { Text(cat.displayName) },
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    onUpdateItem(item.copy(itemName = editName.trim().ifBlank { item.itemName }, brand = editBrand.trim(), category = editCategory))
                    detailItem = null
                }) { Text("Save") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = {
                        onDeleteItem(item)
                        detailItem = null
                    }) {
                        Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                        Text(" Delete")
                    }
                    TextButton(onClick = { detailItem = null }) { Text("Close") }
                }
            },
        )
    }
}
