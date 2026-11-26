package com.llegate.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.llegate.ui.theme.Asphalt700
import com.llegate.ui.theme.Stone100

/** Avatar común: usa la foto validada por /auth/me y nunca inventa una imagen. */
@Composable
fun UserAvatar(
    photoUrl: String?,
    name: String?,
    size: Dp = 44.dp,
    modifier: Modifier = Modifier
) {
    val inicial = name?.trim()?.firstOrNull()?.uppercase()
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(Asphalt700),
        contentAlignment = Alignment.Center
    ) {
        if (!photoUrl.isNullOrBlank()) {
            AsyncImage(
                model = photoUrl,
                contentDescription = "Foto de perfil de ${name?.takeIf { it.isNotBlank() } ?: "usuario"}",
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(size)
            )
        } else if (!inicial.isNullOrBlank()) {
            androidx.compose.material3.Text(
                text = inicial,
                color = Stone100,
                fontSize = (size.value * 0.4f).sp,
                fontWeight = androidx.compose.ui.text.font.FontWeight.Bold
            )
        } else {
            Icon(
                imageVector = Icons.Default.Person,
                contentDescription = "Foto de perfil",
                tint = Stone100,
                modifier = Modifier.size(size * 0.52f)
            )
        }
    }
}
