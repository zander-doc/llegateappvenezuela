package com.llegate.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.llegate.R
import com.llegate.model.AutomotivePartner
import com.llegate.network.Servicio
import com.llegate.ui.components.LlegateBottomNavigationBar
import com.llegate.ui.components.UserAvatar
import com.llegate.ui.theme.Asphalt700
import com.llegate.ui.theme.Asphalt800
import com.llegate.ui.theme.Asphalt900
import com.llegate.ui.theme.Asphalt950
import com.llegate.ui.theme.Emerald500
import com.llegate.ui.theme.NeonOrange500
import com.llegate.ui.theme.RacingYellow500
import com.llegate.ui.theme.Stone100
import com.llegate.ui.theme.Stone400
import com.llegate.util.usd

/** Inicio pasajero: conserva el panel original sin tapar un mapa permanente. */
@Composable
fun HomeDashboardScreen(
    userName: String,
    userPhotoUrl: String?,
    originAddress: String,
    hasPreciseLocation: Boolean,
    partners: List<AutomotivePartner>,
    loadingPartners: Boolean,
    partnersError: Boolean,
    services: List<Servicio>?,
    loadingServices: Boolean,
    servicesError: Boolean,
    showRecharge: Boolean,
    userBalance: Double,
    showDriverMode: Boolean,
    onServiceClick: (Servicio) -> Unit,
    onSearchClick: () -> Unit,
    onOpenMapClick: () -> Unit,
    onEnablePreciseLocation: () -> Unit,
    onRefreshPartners: () -> Unit,
    onRefreshServices: () -> Unit,
    onRechargeClick: () -> Unit,
    onAccountClick: () -> Unit,
    onDriverModeClick: () -> Unit,
    onTabSelected: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val firstName = userName.trim().substringBefore(' ').ifBlank { "mi pana" }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = Asphalt950,
        bottomBar = {
            LlegateBottomNavigationBar(
                currentRoute = "inicio",
                onTabSelected = onTabSelected,
                showRecharge = showRecharge
            )
        }
    ) { contentPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Asphalt950)
                .verticalScroll(rememberScrollState())
                .padding(contentPadding)
                .padding(horizontal = 20.dp)
        ) {
            Spacer(modifier = Modifier.height(20.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "¿Qué quieres hacer,\n$firstName?",
                        color = Stone100,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        lineHeight = 28.sp
                    )
                    Text(text = "Tu ciudad, más cerca.", color = Stone400, fontSize = 13.sp)
                }
                Surface(
                    onClick = onAccountClick,
                    shape = CircleShape,
                    color = Asphalt900,
                    border = BorderStroke(1.dp, Asphalt700),
                    modifier = Modifier.testTag("dashboard_avatar")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        UserAvatar(
                            photoUrl = userPhotoUrl,
                            name = userName,
                            size = 44.dp,
                            modifier = Modifier.padding(3.dp)
                        )
                    }
                }
                if (showDriverMode) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Surface(
                        onClick = onDriverModeClick,
                        shape = CircleShape,
                        color = Asphalt900,
                        border = BorderStroke(1.dp, Asphalt700),
                        modifier = Modifier.testTag("dashboard_driver_mode")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Person,
                                contentDescription = "Cambiar a modo piloto",
                                tint = RacingYellow500,
                                modifier = Modifier.padding(11.dp).size(22.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(18.dp))
            LocationStatusCard(
                address = originAddress,
                hasPreciseLocation = hasPreciseLocation,
                onEnable = onEnablePreciseLocation,
                onOpenMap = onOpenMapClick
            )
            Spacer(modifier = Modifier.height(12.dp))
            Surface(
                onClick = onSearchClick,
                color = Asphalt900,
                shape = RoundedCornerShape(24.dp),
                border = BorderStroke(1.dp, Asphalt800),
                modifier = Modifier.fillMaxWidth().testTag("dashboard_search")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 15.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Search, contentDescription = null, tint = RacingYellow500, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(12.dp))
                    Text("Recorre la ciudad", color = Stone100, fontSize = 15.sp, modifier = Modifier.weight(1f))
                    Text("Buscar", color = RacingYellow500, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
            Text("Nuestros servicios", color = Stone100, fontWeight = FontWeight.Bold, fontSize = 17.sp)
            Spacer(modifier = Modifier.height(12.dp))
            when {
                loadingServices -> Box(modifier = Modifier.fillMaxWidth().padding(18.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = RacingYellow500, modifier = Modifier.size(24.dp))
                }
                servicesError -> ServiceEmptyState(
                    title = "No pudimos cargar los servicios.",
                    subtitle = "Comprueba tu conexión e inténtalo de nuevo.",
                    retry = true,
                    onRetry = onRefreshServices
                )
                services.isNullOrEmpty() -> ServiceEmptyState(
                    title = "Servicios próximamente",
                    subtitle = "Aún no hay servicios publicados para esta ciudad.",
                    retry = false,
                    onRetry = onRefreshServices
                )
                else -> services.chunked(3).forEach { fila ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        fila.forEach { servicio ->
                            ServiceGridCard(
                                servicio = servicio,
                                modifier = Modifier.weight(1f),
                                testTag = "dashboard_service_${servicio.slug}"
                            ) { onServiceClick(servicio) }
                        }
                        repeat(3 - fila.size) { Spacer(modifier = Modifier.weight(1f)) }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                }
            }

            if (showRecharge) {
                Spacer(modifier = Modifier.height(14.dp))
                Surface(
                    color = Asphalt900,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, Asphalt800),
                    modifier = Modifier.fillMaxWidth().testTag("dashboard_wallet")
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.AccountBalanceWallet, contentDescription = null, tint = Emerald500, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Saldo disponible", color = Stone400, fontSize = 12.sp)
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(usd(userBalance), color = Stone100, fontWeight = FontWeight.Bold, fontSize = 22.sp)
                        }
                        Button(
                            onClick = onRechargeClick,
                            colors = ButtonDefaults.buttonColors(containerColor = NeonOrange500, contentColor = Asphalt950),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                            modifier = Modifier.testTag("dashboard_recharge")
                        ) { Text("Recargar", fontWeight = FontWeight.Bold) }
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Aliados comerciales", color = Stone100, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                TextButton(onClick = onAccountClick, modifier = Modifier.testTag("dashboard_account")) {
                    Text("Mi cuenta", color = RacingYellow500, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            when {
                loadingPartners -> Box(modifier = Modifier.fillMaxWidth().padding(18.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = RacingYellow500, modifier = Modifier.size(24.dp))
                }
                partnersError -> PartnerEmptyState("No pudimos cargar los aliados.", "Prueba de nuevo; no mostraremos negocios sin verificar.", true, onRefreshPartners)
                partners.isEmpty() -> PartnerEmptyState("Aliados próximamente", "Aún no hay fichas publicadas para esta ciudad.", false, onRefreshPartners)
                else -> Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    partners.forEachIndexed { index, partner ->
                        AdBannerCard(partner, partnerAccents[index % partnerAccents.size])
                    }
                }
            }
            Spacer(modifier = Modifier.height(32.dp))
        }
    }
}

@Composable
private fun LocationStatusCard(address: String, hasPreciseLocation: Boolean, onEnable: () -> Unit, onOpenMap: () -> Unit) {
    Surface(
        color = Asphalt900,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, if (hasPreciseLocation) Emerald500 else RacingYellow500),
        modifier = Modifier.fillMaxWidth().testTag("dashboard_precise_location")
    ) {
        Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Default.MyLocation,
                contentDescription = null,
                tint = if (hasPreciseLocation) Emerald500 else RacingYellow500,
                modifier = Modifier.size(21.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (hasPreciseLocation) "Ubicación precisa activa" else "Activa la ubicación precisa",
                    color = Stone100,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = if (hasPreciseLocation) address.ifBlank { "Buscando tu dirección…" } else "Necesaria para ubicar recogida y destino en el mapa.",
                    color = Stone400,
                    fontSize = 10.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            TextButton(onClick = if (hasPreciseLocation) onOpenMap else onEnable) {
                Text(if (hasPreciseLocation) "Mapa" else "Activar", color = RacingYellow500, fontSize = 11.sp)
            }
        }
    }
}

@Composable
private fun ServiceEmptyState(title: String, subtitle: String, retry: Boolean, onRetry: () -> Unit) {
    Surface(
        color = Asphalt900,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, Asphalt800),
        modifier = Modifier.fillMaxWidth().testTag("dashboard_services_empty")
    ) {
        Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, color = Stone100, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Spacer(modifier = Modifier.height(3.dp))
                Text(subtitle, color = Stone400, fontSize = 11.sp)
            }
            if (retry) {
                IconButtonRetry(onRetry)
            }
        }
    }
}

@Composable
private fun PartnerEmptyState(title: String, subtitle: String, retry: Boolean, onRetry: () -> Unit) {
    Surface(
        color = Asphalt900,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, Asphalt800),
        modifier = Modifier.fillMaxWidth().testTag("dashboard_partners_empty")
    ) {
        Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, color = Stone100, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                Spacer(modifier = Modifier.height(3.dp))
                Text(subtitle, color = Stone400, fontSize = 11.sp)
            }
            if (retry) {
                IconButtonRetry(onRetry)
            }
        }
    }
}

@Composable
private fun IconButtonRetry(onClick: () -> Unit) {
    TextButton(onClick = onClick) {
        Icon(Icons.Default.Refresh, contentDescription = "Reintentar", tint = RacingYellow500, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun ServiceGridCard(servicio: Servicio, modifier: Modifier = Modifier, testTag: String, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        color = Asphalt900,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, if (servicio.estaEnLanzamiento) Asphalt700 else Asphalt800),
        modifier = modifier.aspectRatio(0.82f).testTag(testTag)
    ) {
        Column(modifier = Modifier.fillMaxSize().padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Image(
                painter = painterResource(serviceIcon(servicio.icon, servicio.slug)),
                contentDescription = servicio.name,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxWidth().weight(1f)
            )
            Text(servicio.name, color = Stone100, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                text = etiquetaEstadoServicio(servicio),
                color = if (servicio.estaEnLanzamiento) Emerald500 else RacingYellow500,
                fontSize = 9.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

internal fun etiquetaEstadoServicio(servicio: Servicio): String =
    if (servicio.estaEnLanzamiento) {
        "Disponible"
    } else {
        servicio.fase?.takeIf { it.isNotBlank() } ?: "Próximamente"
    }

private fun serviceIcon(icon: String, slug: String): Int = when {
    icon.contains("moto", true) || icon == "bike" || slug.contains("moto", true) -> R.drawable.service_motos
    icon.contains("envio", true) || icon.contains("delivery", true) || icon == "package" ||
        slug.contains("envio", true) || slug.contains("delivery", true) -> R.drawable.service_envios
    icon.contains("program", true) || slug.contains("program", true) -> R.drawable.service_programar
    icon.contains("car", true) || icon.contains("taxi", true) || icon.contains("van", true) ||
        icon.contains("bus", true) || icon.contains("truck", true) || slug == "taxi-pana" ||
        slug == "minivan-vip" || slug == "autobus-frontera" || slug == "encomiendas-carga" ||
        slug == "car" || slug == "carro" || slug == "viaje" || slug == "viajes" -> R.drawable.service_viajes
    else -> R.drawable.service_todo
}

@Composable
private fun AdBannerCard(partner: AutomotivePartner, accent: Color) {
    Surface(color = accent, shape = RoundedCornerShape(16.dp), modifier = Modifier.size(190.dp)) {
        Column(modifier = Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Column {
                Text(partner.category.uppercase(), color = Color.White.copy(alpha = 0.82f), fontSize = 9.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(modifier = Modifier.height(5.dp))
                Text(partner.name, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp, lineHeight = 18.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Text(
                text = partner.benefit ?: partner.location.ifBlank { "Aliado verificado" },
                color = Color.White,
                fontWeight = FontWeight.SemiBold,
                fontSize = 11.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private val partnerAccents = listOf(Color(0xFF0085FF), Color(0xFFBD3C35), Color(0xFF007D68))
