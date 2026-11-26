package com.llegate.util

private val TELEFONO_VZLA = Regex("^(0\\d{10}|58\\d{10}|\\d{10})$")
private val NOMBRE_PERSONA = Regex("^[A-Za-zÁÉÍÓÚÜÑáéíóúüñ' -]{3,}$")
private val REFERENCIA_PAGO_MOVIL = Regex("^\\d{6,12}$")

fun digitos(valor: String): String = valor.filter { it.isDigit() }

fun esTelefonoVenezolano(valor: String): Boolean = TELEFONO_VZLA.matches(digitos(valor))

/** Acepta 0414 1234567, 4141234567, 584141234567 o +584141234567 y devuelve E.164. */
fun aE164Venezuela(valor: String): String? {
  val limpio = digitos(valor)
  return when {
    limpio.length == 12 && limpio.startsWith("58") -> "+$limpio"
    limpio.length == 11 && limpio.startsWith("0") -> "+58${limpio.substring(1)}"
    limpio.length == 10 -> "+58$limpio"
    else -> null
  }
}

fun esNombrePersona(valor: String): Boolean = NOMBRE_PERSONA.matches(valor.trim())

/** La referencia que da el banco: la API la exige exacta, de 6 a 12 dígitos. */
fun esReferenciaPagoMovil(valor: String): Boolean = REFERENCIA_PAGO_MOVIL.matches(valor.trim())

fun enmascararTelefono(valor: String?): String {
  val texto = valor?.trim().orEmpty()
  if (texto.isEmpty() || texto.equals("null", ignoreCase = true)) return "No disponible"
  val limpio = digitos(texto)
  if (limpio.length < 6) return texto
  val prefijo = if (texto.startsWith("+")) "+${limpio.take(2)} " else ""
  return "$prefijo••• ${limpio.takeLast(4)}"
}
