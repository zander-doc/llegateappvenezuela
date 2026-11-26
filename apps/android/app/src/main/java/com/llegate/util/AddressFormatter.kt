package com.llegate.util

import android.location.Address

/** Evita que un Plus Code o un número de portal aparezcan como dirección principal. */
internal fun esPlusCode(valor: String?): Boolean {
    val texto = valor?.trim().orEmpty()
    if ('+' !in texto || texto.length !in 5..16) return false
    val partes = texto.split('+')
    return partes.size == 2 && partes.all { parte ->
        parte.isNotEmpty() && parte.all(Char::isLetterOrDigit) && parte.any(Char::isLetter)
    }
}

/** Dirección legible de Android; `featureName` no se usa porque puede ser un Plus Code. */
internal fun direccionLegible(address: Address?): String? {
    if (address == null) return null
    val via = listOf(address.thoroughfare, address.subThoroughfare)
        .filter { !it.isNullOrBlank() }
        .joinToString(" ")
        .takeIf { it.isNotBlank() && !esPlusCode(it) }
    val sector = listOf(address.subLocality, address.locality)
        .firstOrNull { !it.isNullOrBlank() && !esPlusCode(it) }
        ?.trim()
    return via ?: sector
}
