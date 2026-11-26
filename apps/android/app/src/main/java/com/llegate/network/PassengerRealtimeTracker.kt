package com.llegate.network

import com.llegate.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import java.util.concurrent.TimeUnit

private const val PROTOCOLO_REALTIME = "llegate-realtime-v1"
private val ticketRealtimeRegex = Regex("[A-Za-z0-9_-]{20,128}")
private val hostPrivadoDebug = Regex(
    "^(?:10\\.\\d{1,3}\\.\\d{1,3}\\.\\d{1,3}|192\\.168\\.\\d{1,3}\\.\\d{1,3}|" +
        "172\\.(?:1[6-9]|2\\d|3[01])\\.\\d{1,3}\\.\\d{1,3})$"
)

/**
 * Canal privado del pasajero. El ticket de un solo uso viaja como subprotocolo
 * WebSocket, nunca en la URL; cada reconexión vuelve a pedir ticket y reconcilia
 * la última posición por HTTP para no depender solo de LISTEN/NOTIFY.
 */
class PassengerRealtimeTracker(
    private val repository: TrackingRepository,
    private val scope: CoroutineScope,
    private val onLocation: (RemoteDriverLocation) -> Unit,
    private val onConnectionChange: (Boolean) -> Unit,
    private val onError: (String) -> Unit,
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .pingInterval(25, TimeUnit.SECONDS)
        .build()
) {
    @Volatile
    private var activeTripId: String? = null
    @Volatile
    private var socket: WebSocket? = null
    @Volatile
    private var job: Job? = null
    @Volatile
    private var generacionConexion = 0L

    @Synchronized
    fun start(tripId: String) {
        if (activeTripId == tripId && job?.isActive == true) return
        stop()
        activeTripId = tripId
        val generacion = generacionConexion
        job = scope.launch {
            var intentos = 0
            while (isActive && conexionVigente(tripId, generacion)) {
                onConnectionChange(false)
                var socketActual: WebSocket? = null
                var cierreDefinitivo = false
                try {
                    val ticket = repository.crearTicketRealtime(tripId)
                    validarCanal(ticket)
                    val request = Request.Builder()
                        .url(ticket.wsUrl)
                        .header("Sec-WebSocket-Protocol", "${ticket.protocol}, ${ticket.ticket}")
                        .build()
                    val cierre = CompletableDeferred<Unit>()
                    val nuevoSocket = client.newWebSocket(request, object : WebSocketListener() {
                        override fun onOpen(webSocket: WebSocket, response: Response) {
                            if (!conexionVigente(tripId, generacion)) {
                                webSocket.cancel()
                                return
                            }
                            intentos = 0
                            onConnectionChange(true)
                            // La instantánea del socket llega justo después; HTTP cubre
                            // además cualquier evento perdido mientras LISTEN se reconectaba.
                            scope.launch {
                                try {
                                    if (!conexionVigente(tripId, generacion)) return@launch
                                    val ubicacion = repository.obtenerUbicacion(tripId)
                                    if (conexionVigente(tripId, generacion) && ubicacion != null) onLocation(ubicacion)
                                } catch (fallo: CancellationException) {
                                    throw fallo
                                } catch (_: Exception) {
                                    // El socket sigue siendo útil; el próximo reintento reconcilia.
                                }
                            }
                        }

                        override fun onMessage(webSocket: WebSocket, text: String) {
                            if (!conexionVigente(tripId, generacion)) return
                            val evento = runCatching { JSONObject(text) }.getOrNull() ?: return
                            val tipo = evento.stringOrNull("tipo")
                            if (tipo == "tracking_closed") cierreDefinitivo = true
                            val ubicacion = when (tipo) {
                                "snapshot", "driver_location" -> remoteLocationFrom(evento, tripId)
                                "tracking_closed" -> remoteLocationFrom(evento, tripId)?.copy(online = false)
                                else -> null
                            }
                            if (ubicacion?.tripId == tripId) onLocation(ubicacion)
                        }

                        override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                            cierre.complete(Unit)
                            if (conexionVigente(tripId, generacion)) {
                                onConnectionChange(false)
                                if (intentos == 0) onError("No se pudo mantener la ubicación en tiempo real.")
                            }
                        }

                        override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                            cierre.complete(Unit)
                            if (conexionVigente(tripId, generacion)) onConnectionChange(false)
                        }

                        override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                            cierre.complete(Unit)
                            if (conexionVigente(tripId, generacion)) onConnectionChange(false)
                        }
                    })
                    socketActual = nuevoSocket
                    synchronized(this@PassengerRealtimeTracker) {
                        if (!conexionVigente(tripId, generacion)) {
                            nuevoSocket.cancel()
                            return@launch
                        }
                        socket = nuevoSocket
                    }
                    cierre.await()
                } catch (fallo: CancellationException) {
                    throw fallo
                } catch (fallo: ApiException) {
                    if (!conexionVigente(tripId, generacion)) break
                    onConnectionChange(false)
                    onError(fallo.message)
                    if (fallo.httpStatus in setOf(401, 403, 404, 409, 410, 422)) break
                } catch (_: Exception) {
                    if (!conexionVigente(tripId, generacion)) break
                    onConnectionChange(false)
                    onError("No se pudo abrir la ubicación en tiempo real.")
                } finally {
                    // Cada intento cancela únicamente su socket local: el finally de
                    // un viaje anterior nunca puede cerrar el canal del viaje nuevo.
                    socketActual?.cancel()
                    synchronized(this@PassengerRealtimeTracker) {
                        if (socket === socketActual) socket = null
                    }
                }

                if (cierreDefinitivo) break
                if (isActive && conexionVigente(tripId, generacion)) {
                    val esperaMs = minOf(30_000L, 1_000L shl minOf(intentos, 5))
                    intentos += 1
                    delay(esperaMs)
                }
            }
        }
    }

    @Synchronized
    fun stop() {
        activeTripId = null
        generacionConexion += 1
        socket?.cancel()
        socket = null
        job?.cancel()
        job = null
        onConnectionChange(false)
    }

    private fun conexionVigente(tripId: String, generacion: Long): Boolean =
        activeTripId == tripId && generacionConexion == generacion

    private fun validarCanal(ticket: RealtimeTicket) {
        val url = runCatching { ticket.wsUrl.toHttpUrl() }.getOrNull()
            ?: throw ApiException(502, "realtime_invalido", "El canal de tracking no es válido.")
        val desarrolloLocal = BuildConfig.DEBUG && url.scheme == "ws" &&
            (url.host in setOf("127.0.0.1", "localhost", "10.0.2.2") || hostPrivadoDebug.matches(url.host))
        if (url.scheme != "wss" && !desarrolloLocal) {
            throw ApiException(502, "realtime_inseguro", "El canal de tracking debe ser seguro.")
        }
        if (ticket.protocol != PROTOCOLO_REALTIME) {
            throw ApiException(502, "realtime_invalido", "El protocolo de tracking no es válido.")
        }
        if (!ticket.ticket.matches(ticketRealtimeRegex)) {
            throw ApiException(502, "ticket_invalido", "El servidor no emitió un ticket válido.")
        }
    }
}
