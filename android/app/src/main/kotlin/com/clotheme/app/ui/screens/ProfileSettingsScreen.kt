package com.clotheme.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.clotheme.core.designsystem.ChampagneGold
import com.clotheme.core.designsystem.EditorialPrimaryButton
import com.clotheme.core.designsystem.EditorialSectionHeader
import com.clotheme.core.designsystem.SageSuccess
import com.clotheme.core.model.CapturedPerson
import com.clotheme.core.model.TryOnResult
import com.clotheme.core.model.UserProfile
import com.clotheme.core.network.AppPreferences
import com.clotheme.core.network.HealthResponseDto
import java.io.File

@Composable
fun ProfileSettingsScreen(
    profile: UserProfile,
    preferences: AppPreferences,
    captures: List<CapturedPerson>,
    results: List<TryOnResult>,
    backendHealth: Result<HealthResponseDto>?,
    onSaveProfile: (String, String) -> Unit,
    onSaveBackendConfig: (String, String, String) -> Unit,
    onCheckHealth: () -> Unit,
    onToggleAutoDelete: (Boolean) -> Unit,
    onSelectDarkMode: (String) -> Unit,
    onOpenResult: (TryOnResult) -> Unit,
    onDeleteResult: (TryOnResult) -> Unit,
    onDeleteCapture: (CapturedPerson) -> Unit,
    onDeleteAllData: () -> Unit,
) {
    var name by remember(profile.name) { mutableStateOf(profile.name) }
    var email by remember(profile.email) { mutableStateOf(profile.email) }
    var backendUrl by remember(preferences.backendBaseUrl) { mutableStateOf(preferences.backendBaseUrl) }
    var apiKey by remember(preferences.apiKey) { mutableStateOf(preferences.apiKey) }
    var provider by remember(preferences.preferredProvider) { mutableStateOf(preferences.preferredProvider) }
    var showPrivacyPolicy by remember { mutableStateOf(false) }
    var showWipeConfirm by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        item {
            EditorialSectionHeader(
                title = "Profile & Settings",
                subtitle = "Local-first privacy, AI engine & saved studio history",
            )
        }

        // User Profile Card
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Local Profile", style = MaterialTheme.typography.titleLarge)
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Display Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = email,
                        onValueChange = { email = it },
                        label = { Text("Email (optional, stored locally)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    EditorialPrimaryButton(
                        text = "Save Profile",
                        onClick = { onSaveProfile(name, email) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }

        // AI Processing Backend Configuration
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("AI Processing Engine", style = MaterialTheme.typography.titleLarge)
                    Text(
                        "Connect to your ClotheMe FastAPI backend (HTTPS recommended for production).",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = backendUrl,
                        onValueChange = { backendUrl = it },
                        label = { Text("Backend Base URL") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = apiKey,
                        onValueChange = { apiKey = it },
                        label = { Text("Backend X-API-Key (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text("Preferred VTON Provider", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("fal" to "Fal.ai", "replicate" to "Replicate", "self_hosted" to "Self-Hosted GPU").forEach { (id, label) ->
                            FilterChip(
                                selected = provider == id,
                                onClick = { provider = id },
                                label = { Text(label) },
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        EditorialPrimaryButton(
                            text = "Save & Test",
                            onClick = { onSaveBackendConfig(backendUrl, apiKey, provider) },
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedButton(
                            onClick = onCheckHealth,
                            modifier = Modifier.weight(1f).height(52.dp),
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            Text("Check Status")
                        }
                    }
                    backendHealth?.fold(
                        onSuccess = { health ->
                            val ready = health.providers.filter { it.configured }.joinToString { it.name }
                            Text(
                                text = "Connected (${health.appName}). Ready providers: ${ready.ifBlank { "None — configure keys in backend/.env" }}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (ready.isNotBlank()) SageSuccess else ChampagneGold,
                            )
                        },
                        onFailure = { err ->
                            Text(
                                text = "Unreachable: ${err.message}",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error,
                            )
                        },
                    )
                }
            }
        }

        // Outfit History (Section 11)
        if (results.isNotEmpty()) {
            item {
                EditorialSectionHeader(
                    title = "Outfit History",
                    subtitle = "${results.size} generated try-on(s)",
                )
                Spacer(Modifier.height(10.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(results, key = { it.resultId }) { res ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            AsyncImage(
                                model = File(res.generatedImagePath),
                                contentDescription = "History item",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(width = 100.dp, height = 140.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { onOpenResult(res) },
                            )
                            IconButton(onClick = { onDeleteResult(res) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete result", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }

        // Saved Captured Photographs
        if (captures.isNotEmpty()) {
            item {
                EditorialSectionHeader(
                    title = "Saved Photographs",
                    subtitle = "Tap trash to permanently delete any captured photo",
                )
                Spacer(Modifier.height(10.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(captures, key = { it.captureId }) { cap ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            AsyncImage(
                                model = File(cap.originalImagePath),
                                contentDescription = cap.label,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(84.dp)
                                    .clip(RoundedCornerShape(12.dp)),
                            )
                            IconButton(onClick = { onDeleteCapture(cap) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete capture", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }

        // Appearance & Privacy Controls (Section 9)
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline),
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.Shield, contentDescription = null, tint = ChampagneGold)
                        Text("Privacy & Appearance", style = MaterialTheme.typography.titleLarge)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Auto-delete captures after try-on", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Removes captured person photos once generation finishes.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = preferences.autoDeleteCapturesAfterTryOn,
                            onCheckedChange = onToggleAutoDelete,
                        )
                    }

                    Text("Theme", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("system" to "System", "light" to "Light", "dark" to "Dark").forEach { (id, label) ->
                            FilterChip(
                                selected = preferences.darkModeOverride == id,
                                onClick = { onSelectDarkMode(id) },
                                label = { Text(label) },
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = { showPrivacyPolicy = true },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Text("Read Privacy Policy & Consent Notice")
                    }

                    OutlinedButton(
                        onClick = { showWipeConfirm = true },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Icon(Icons.Default.DeleteForever, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                        Text("  Delete All Personal Data", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }

        item {
            Text(
                text = "ClotheMe v1.0.0 · Privacy-First AI Virtual Fitting Room",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 24.dp),
            )
        }
    }

    if (showPrivacyPolicy) {
        AlertDialog(
            onDismissRequest = { showPrivacyPolicy = false },
            title = { Text("Privacy & Data Retention") },
            text = {
                Text(
                    "• Your wardrobe, captured photos, and generated outfits are stored privately on your device.\n" +
                        "• Images sent to the ClotheMe AI backend are used solely to generate your requested try-on and are purged immediately after download (or automatically at TTL expiry).\n" +
                        "• ClotheMe never uses your photographs for AI model training and never shares them with unauthorized third parties.\n" +
                        "• Only upload or capture photographs of individuals who have given explicit consent.",
                )
            },
            confirmButton = {
                TextButton(onClick = { showPrivacyPolicy = false }) { Text("Understood") }
            },
        )
    }

    if (showWipeConfirm) {
        AlertDialog(
            onDismissRequest = { showWipeConfirm = false },
            title = { Text("Delete All Personal Data?") },
            text = {
                Text("This permanently deletes your wardrobe items, captured photos, saved outfits, and try-on history from this device.")
            },
            confirmButton = {
                TextButton(onClick = {
                    onDeleteAllData()
                    showWipeConfirm = false
                }) { Text("Delete Everything", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { showWipeConfirm = false }) { Text("Cancel") }
            },
        )
    }
}
