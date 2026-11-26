package com.llegate.util

/** La ausencia de cuenta conserva el flujo de pruebas/registro; una cuenta cliente nunca recarga. */
internal fun permiteRecarga(rol: String?): Boolean = rol != "cliente"
