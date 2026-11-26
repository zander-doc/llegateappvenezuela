package com.llegate.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.llegate.data.geocoder.AddressGeocoder
import com.llegate.data.geocoder.mergeAddressSuggestions
import com.llegate.model.LocationPoint
import com.llegate.ui.theme.Asphalt700
import com.llegate.ui.theme.Asphalt800
import com.llegate.ui.theme.Asphalt900
import com.llegate.ui.theme.Asphalt950
import com.llegate.ui.theme.Emerald500
import com.llegate.ui.theme.RacingRed500
import com.llegate.ui.theme.RacingYellow500
import com.llegate.ui.theme.Stone100
import com.llegate.ui.theme.Stone300
import com.llegate.ui.theme.Stone400
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

enum class AddressBookTab(val label: String) {
    RECENT("Recientes"),
    VISITED("Visitados"),
    FAVORITES("Favoritos")
}

@Composable
fun AddressSearchScreen(
    originText: String,
    destinationText: String,
    popularDestinations: List<LocationPoint>,
    recentDestinations: List<LocationPoint>,
    visitedDestinations: List<LocationPoint>,
    favoriteDestinations: List<LocationPoint>,
    addressBookTab: AddressBookTab,
    onAddressBookTabChange: (AddressBookTab) -> Unit,
    onBackClick: () -> Unit,
    onOriginClick: () -> Unit,
    onSelectFromMapClick: () -> Unit,
    onDestinationSelected: (LocationPoint) -> Unit,
    originLocation: LocationPoint? = null,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val geocoder = remember(context) { AddressGeocoder(context) }
    val addresses = when (addressBookTab) {
        AddressBookTab.RECENT -> recentDestinations
        AddressBookTab.VISITED -> visitedDestinations
        AddressBookTab.FAVORITES -> favoriteDestinations
    }
    var isSearching by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var geocodedDestinations by remember { mutableStateOf(emptyList<LocationPoint>()) }
    var isLoadingSuggestions by remember { mutableStateOf(false) }
    var suggestionError by remember { mutableStateOf<String?>(null) }
    val localMatches = popularDestinations.filter {
        it.title.contains(searchQuery, ignoreCase = true) ||
            it.subtitle.contains(searchQuery, ignoreCase = true)
    }
    val searchResults = mergeAddressSuggestions(geocodedDestinations, localMatches)

    LaunchedEffect(
        isSearching,
        searchQuery,
        originLocation?.lat,
        originLocation?.lng
    ) {
        val query = searchQuery.trim()
        geocodedDestinations = emptyList()
        suggestionError = null
        if (!isSearching || query.length < 3) {
            isLoadingSuggestions = false
            return@LaunchedEffect
        }
        isLoadingSuggestions = true
        delay(450L)
        try {
            geocodedDestinations = geocoder.search(
                query = query,
                nearLatitude = originLocation?.lat,
                nearLongitude = originLocation?.lng
            )
            isLoadingSuggestions = false
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: IOException) {
            isLoadingSuggestions = false
            suggestionError = "No se pudieron consultar calles. Revisa tu conexión o elige un punto en el mapa."
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Asphalt950)
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            IconButton(
                onClick = onBackClick,
                modifier = Modifier.testTag("address_search_back")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Volver al inicio",
                    tint = Stone100
                )
            }
            Text(
                text = "Direcciones de viaje",
                color = Stone100,
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(start = 8.dp)
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        Surface(
            shape = RoundedCornerShape(20.dp),
            color = Asphalt900,
            border = BorderStroke(1.dp, Asphalt700)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                AddressField(
                    label = "ORIGEN",
                    value = originText,
                    icon = Icons.Default.MyLocation,
                    iconTint = Emerald500,
                    testTag = "address_origin_field",
                    onClick = onOriginClick
                )
                Box(
                    modifier = Modifier
                        .padding(start = 4.dp)
                        .width(1.dp)
                        .height(1.dp)
                        .background(Asphalt700)
                )
                AddressField(
                    label = "DESTINO",
                    value = destinationText,
                    icon = Icons.Default.LocationOn,
                    iconTint = RacingRed500,
                    trailingIcon = Icons.Default.Add,
                    testTag = "address_destination_field",
                    onClick = { isSearching = true }
                )
            }
        }

        if (isSearching) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp)
                    .testTag("address_destination_search"),
                placeholder = { Text("Buscar calle, plaza o comercio", color = Stone400) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                trailingIcon = {
                    IconButton(
                        onClick = {
                            isSearching = false
                            searchQuery = ""
                            geocodedDestinations = emptyList()
                            suggestionError = null
                        },
                        modifier = Modifier.testTag("address_destination_search_close")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Cerrar búsqueda",
                            tint = Stone300
                        )
                    }
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = RacingYellow500,
                    unfocusedBorderColor = Asphalt700,
                    focusedTextColor = Stone100,
                    unfocusedTextColor = Stone100
                )
            )
            if (isLoadingSuggestions) {
                Row(
                    modifier = Modifier.padding(vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(17.dp),
                        strokeWidth = 2.dp,
                        color = RacingYellow500
                    )
                    Text(
                        text = "Buscando calles y lugares…",
                        color = Stone300,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(start = 10.dp)
                    )
                }
            }
            suggestionError?.let { message ->
                Text(
                    text = message,
                    color = Stone400,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(vertical = 12.dp)
                )
            }
            if (searchResults.isNotEmpty()) {
                Text(
                    text = "Calles y lugares sugeridos",
                    color = Stone300,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(top = 10.dp, bottom = 6.dp)
                )
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp)
                        .padding(top = 2.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(searchResults, key = { "suggestion:${it.title}:${it.lat}:${it.lng}" }) { point ->
                        Card(
                            onClick = {
                                isSearching = false
                                searchQuery = ""
                                onDestinationSelected(point)
                            },
                            colors = CardDefaults.cardColors(containerColor = Asphalt900),
                            border = BorderStroke(1.dp, Asphalt800),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.LocationOn, null, tint = RacingYellow500)
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text(point.title, color = Stone100, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        point.subtitle,
                                        color = Stone400,
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            } else if (!isLoadingSuggestions && suggestionError == null && searchQuery.trim().length >= 3) {
                Text(
                    text = "No encontramos calles con esa búsqueda. Prueba otro nombre o selecciona el punto en el mapa.",
                    color = Stone400,
                    fontSize = 13.sp,
                    modifier = Modifier.padding(vertical = 12.dp)
                )
            }
        }

        Surface(
            shape = RoundedCornerShape(14.dp),
            color = Asphalt900,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 16.dp)
                .clickable(onClick = onSelectFromMapClick)
                .testTag("select_destination_from_map")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 15.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.LocationOn,
                    contentDescription = null,
                    tint = Emerald500
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = "Selecciona la dirección desde el mapa",
                    color = Emerald500,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.padding(top = 22.dp, bottom = 10.dp)
        ) {
            AddressBookTab.values().forEach { tab ->
                FilterChip(
                    selected = addressBookTab == tab,
                    onClick = { onAddressBookTabChange(tab) },
                    label = { Text(tab.label) },
                    leadingIcon = {
                        Icon(
                            imageVector = when (tab) {
                                AddressBookTab.RECENT -> Icons.Default.History
                                AddressBookTab.VISITED -> Icons.Default.CheckCircle
                                AddressBookTab.FAVORITES -> Icons.Default.Favorite
                            },
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    modifier = Modifier.testTag(
                        when (tab) {
                            AddressBookTab.RECENT -> "recent_destinations_tab"
                            AddressBookTab.VISITED -> "visited_destinations_tab"
                            AddressBookTab.FAVORITES -> "favorite_destinations_tab"
                        }
                    )
                )
            }
        }

        Text(
            text = "Recientes y visitados se guardan en este dispositivo. Un lugar visitado se añade solo al completar un viaje con coordenadas.",
            color = Stone400,
            fontSize = 11.sp,
            modifier = Modifier.padding(bottom = 10.dp)
        )

        if (addresses.isEmpty()) {
            Text(
                text = when (addressBookTab) {
                    AddressBookTab.RECENT -> "Tus destinos seleccionados aparecerán aquí."
                    AddressBookTab.VISITED -> "Aquí verás destinos de viajes completados con ubicación."
                    AddressBookTab.FAVORITES -> "Todavía no tienes direcciones favoritas guardadas."
                },
                color = Stone400,
                fontSize = 13.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 18.dp)
            )
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(
                    items = addresses,
                    key = { "${it.lat}:${it.lng}:${it.title}" }
                ) { point ->
                    Card(
                        onClick = { onDestinationSelected(point) },
                        colors = CardDefaults.cardColors(containerColor = Asphalt900),
                        border = BorderStroke(1.dp, Asphalt800),
                        shape = RoundedCornerShape(13.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("quick_destination_${point.title.hashCode()}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = when (addressBookTab) {
                                    AddressBookTab.RECENT -> Icons.Default.History
                                    AddressBookTab.VISITED -> Icons.Default.CheckCircle
                                    AddressBookTab.FAVORITES -> Icons.Default.Favorite
                                },
                                contentDescription = null,
                                tint = RacingYellow500,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = point.title,
                                    color = Stone100,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (point.subtitle.isNotBlank()) {
                                    Text(
                                        text = point.subtitle,
                                        color = Stone400,
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AddressField(
    label: String,
    value: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    iconTint: androidx.compose.ui.graphics.Color,
    testTag: String,
    onClick: () -> Unit,
    trailingIcon: androidx.compose.ui.graphics.vector.ImageVector? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                color = Stone400,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp
            )
            Text(
                text = value,
                color = Stone100,
                fontSize = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        trailingIcon?.let {
            Icon(imageVector = it, contentDescription = "Buscar destino", tint = Stone300)
        }
    }
}
