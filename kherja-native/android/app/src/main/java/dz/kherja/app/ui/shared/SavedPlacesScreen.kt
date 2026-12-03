package dz.kherja.app.ui.shared

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Work
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import dz.kherja.app.R
import dz.kherja.app.data.model.SavedAddress
import dz.kherja.app.ui.theme.KherjaDestructiveTextButton
import dz.kherja.app.ui.theme.KherjaTextButton
import dz.kherja.app.ui.theme.RoyalBlue
import dz.kherja.app.ui.viewmodel.SavedPlacesViewModel
import dz.kherja.app.ui.theme.SecondaryGray
import dz.kherja.app.ui.theme.premiumPageBackground

/**
 * Saved places: add / edit / delete (GET/POST/PATCH/DELETE /users/me/addresses).
 *
 * Stitch P59 (Dec 2026): top bar (back + "Saved Addresses"), one card
 * per place — Home / Work / Family with its icon, name and address,
 * Edit action — and "Add New Address" as the primary button at the
 * bottom. The rows show the REAL saved places from the server (Hay
 * Hydra home, Bab Ezzouar work, El Biar family in the seed data); the
 * label icon follows the saved label (home / work / other).
 */
@Composable
fun SavedPlacesScreen(vm: SavedPlacesViewModel, navController: NavController? = null) {
    val places by vm.places.collectAsState()
    val message by vm.message.collectAsState()
    var showForm by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<SavedAddress?>(null) }
    var label by remember { mutableStateOf("home") }
    var name by remember { mutableStateOf("") }
    var addressText by remember { mutableStateOf("") }

    LaunchedEffect(Unit) { vm.refresh() }

    LazyColumn(modifier = Modifier.fillMaxSize().premiumPageBackground().padding(16.dp)) {
        item {
            OfflineBanner()
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (navController != null) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .background(Color.White, CircleShape)
                            .clickable { navController.popBackStack() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = null,
                            tint = Color.Black,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                Text(
                    stringResource(R.string.saved_places_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f).padding(horizontal = 8.dp)
                )
                if (navController != null) Spacer(modifier = Modifier.size(40.dp))
            }
            Spacer(modifier = Modifier.padding(top = 8.dp))
            if (places.isEmpty()) {
                Text(stringResource(R.string.saved_places_empty), color = SecondaryGray)
            }
            message?.let {
                Text(
                    when (it) {
                        "saved" -> stringResource(R.string.saved_places_saved)
                        "deleted" -> stringResource(R.string.saved_places_deleted)
                        else -> it
                    },
                    color = SecondaryGray
                )
            }
        }
        items(places) { place ->
            // Stitch P59 row: label icon (Home / Work / Family) + name
            // + address, Edit / Delete actions. Title is the saved name
            // (or label); the subtitle is the real address.
            val (icon, labelText) = when (place.label) {
                "home" -> Icons.Filled.Home to stringResource(R.string.saved_places_home)
                "work" -> Icons.Filled.Work to stringResource(R.string.saved_places_work)
                else -> Icons.Filled.Favorite to (place.name ?: stringResource(R.string.saved_places_family))
            }
            BubuCard(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .background(RoyalBlue.copy(alpha = 0.10f), RoundedCornerShape(12.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = RoyalBlue,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f).padding(start = 12.dp)
                    ) {
                        Text(
                            place.name ?: labelText,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            place.addressText,
                            style = MaterialTheme.typography.bodySmall,
                            color = SecondaryGray
                        )
                        Text(
                            labelText,
                            style = MaterialTheme.typography.bodySmall,
                            color = SecondaryGray
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        KherjaTextButton(
                            text = stringResource(R.string.saved_places_edit),
                            onClick = {
                                editing = place
                                label = place.label
                                name = place.name ?: ""
                                addressText = place.addressText
                                showForm = true
                            }
                        )
                        KherjaDestructiveTextButton(
                            text = stringResource(R.string.saved_places_delete),
                            onClick = { vm.delete(place) }
                        )
                    }
                }
            }
        }
        item {
            Spacer(modifier = Modifier.padding(top = 8.dp))
            BubuPrimaryButton(
                text = stringResource(R.string.saved_places_add_new),
                onClick = {
                    editing = null
                    label = "home"
                    name = ""
                    addressText = ""
                    showForm = true
                }
            )
        }
    }

    if (showForm) {
        AlertDialog(
            onDismissRequest = { showForm = false },
            title = { Text(stringResource(if (editing == null) R.string.saved_places_add else R.string.saved_places_edit)) },
            text = {
                Column {
                    Row {
                        listOf("home" to R.string.saved_places_home, "work" to R.string.saved_places_work, "other" to R.string.saved_places_other).forEach { (value, labelRes) ->
                            FilterChip(
                                selected = label == value,
                                onClick = { label = value },
                                label = { Text(stringResource(labelRes)) },
                                modifier = Modifier.padding(end = 4.dp)
                            )
                        }
                    }
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text(stringResource(R.string.auth_profile_name)) },
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                    )
                    OutlinedTextField(
                        value = addressText,
                        onValueChange = { addressText = it },
                        label = { Text(stringResource(R.string.saved_places_address)) },
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showForm = false
                        val target = editing
                        if (target == null) vm.add(label, name.ifBlank { null }, addressText)
                        else vm.update(target, name.ifBlank { null }, addressText)
                    },
                    enabled = addressText.isNotBlank()
                ) { Text(stringResource(R.string.common_save)) }
            },
            dismissButton = {
                TextButton(onClick = { showForm = false }) { Text(stringResource(R.string.common_cancel)) }
            }
        )
    }
}
