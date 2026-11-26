package com.llegate.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.llegate.ui.theme.Asphalt700
import com.llegate.ui.theme.Asphalt900
import com.llegate.ui.theme.Asphalt950
import com.llegate.ui.theme.RacingRed500
import com.llegate.ui.theme.RacingYellow500
import com.llegate.ui.theme.Stone100
import com.llegate.ui.theme.Stone300
import com.llegate.ui.theme.Stone400
import java.util.Locale
import kotlin.math.asin
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

@Composable
fun MapDestinationCard(
    streetName: String,
    sectorName: String,
    distanceText: String,
    estimatedPriceUsd: Double,
    onConfirmClick: () -> Unit,
    confirmEnabled: Boolean = true,
    validationMessage: String? = null,
    modifier: Modifier = Modifier
) {
    Surface(
        color = Asphalt900,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        shadowElevation = 16.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 340.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 14.dp)
        ) {
            Box(
                modifier = Modifier
                    .width(40.dp)
                    .height(4.dp)
                    .background(Stone400.copy(alpha = 0.4f), RoundedCornerShape(2.dp))
                    .align(Alignment.CenterHorizontally)
            )

            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = "DESTINO SELECCIONADO",
                color = RacingYellow500,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = streetName,
                color = Stone100,
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = sectorName,
                color = Stone300,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = distanceText,
                color = Stone400.copy(alpha = 0.8f),
                fontSize = 12.sp
            )
            validationMessage?.let { mensaje ->
                Spacer(modifier = Modifier.height(6.dp))
                Text(text = mensaje, color = RacingRed500, fontSize = 12.sp)
            }
            Spacer(modifier = Modifier.height(10.dp))

            if (validationMessage == null || confirmEnabled) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (confirmEnabled) {
                            String.format(Locale.US, "\$%.2f", estimatedPriceUsd)
                        } else {
                            "Calculando tarifa…"
                        },
                        color = Stone100,
                        fontSize = if (confirmEnabled) 24.sp else 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Tarifa estimada",
                        color = Stone400,
                        fontSize = 12.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            Button(
                onClick = onConfirmClick,
                enabled = confirmEnabled,
                colors = ButtonDefaults.buttonColors(
                    containerColor = RacingYellow500,
                    contentColor = Asphalt950,
                    disabledContainerColor = Asphalt700,
                    disabledContentColor = Stone400
                ),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
            ) {
                Text(
                    text = "Continuar con este destino",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

/** Evita que una ruta válida de menos de 100 m aparezca como “0.0 km”. */
internal fun formatoDistanciaRuta(distanciaKm: Double): String {
    if (distanciaKm >= 0.1) {
        return String.format(Locale.US, "%.1f km", distanciaKm)
    }
    val metros = (distanciaKm * 1000).roundToInt()
    return if (metros > 0) "$metros m" else "<1 m"
}

/** Distancia sobre la superficie terrestre, en metros, para validar origen y destino. */
internal fun distanciaGeodesicaMetros(
    latitud1: Double,
    longitud1: Double,
    latitud2: Double,
    longitud2: Double
): Double {
    val radioTierraMetros = 6_371_000.0
    val deltaLatitud = Math.toRadians(latitud2 - latitud1)
    val deltaLongitud = Math.toRadians(longitud2 - longitud1)
    val latitud1Rad = Math.toRadians(latitud1)
    val latitud2Rad = Math.toRadians(latitud2)
    val a = sin(deltaLatitud / 2).let { it * it } +
        sin(deltaLongitud / 2).let { it * it } *
        kotlin.math.cos(latitud1Rad) * kotlin.math.cos(latitud2Rad)
    return 2 * radioTierraMetros * asin(sqrt(a).coerceIn(0.0, 1.0))
}
