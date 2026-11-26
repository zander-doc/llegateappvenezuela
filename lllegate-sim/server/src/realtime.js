import { createHash, randomBytes } from "node:crypto";
import pg from "pg";
import { WebSocket, WebSocketServer } from "ws";
import { config } from "./config.js";
import { rpc } from "./db.js";

export const REALTIME_PROTOCOL = "llegate-realtime-v1";
export const REALTIME_PATH = "/realtime";
const CANAL_TRACKING = "llegate_tracking";
const LATIDO_MS = 30_000;

// Las salas incluyen el pasajero: una credencial de un viaje nunca recibe los
// eventos de otro, aunque en el futuro se emita un ticket a otro participante.
const salas = new Map();
let servidorHttp = null;
let webSocketServer = null;
let clienteEscucha = null;
let latido = null;
let reintento = null;
let detenido = false;

export function nuevoTicketRealtime() {
  return randomBytes(32).toString("base64url");
}

export function hashTicketRealtime(ticket) {
  return createHash("sha256").update(String(ticket)).digest("hex");
}

export function urlRealtime() {
  const url = new URL(config.publicBaseUrl);
  url.protocol = url.protocol === "https:" ? "wss:" : "ws:";
  url.pathname = REALTIME_PATH;
  url.search = "";
  url.hash = "";
  return url.toString();
}

function claveSala(viajeId, pasajeroId) {
  return `${viajeId}:${pasajeroId}`;
}

function difundir(evento) {
  if (!evento?.viaje_id || !evento?.pasajero_id) return;
  const sala = salas.get(claveSala(evento.viaje_id, evento.pasajero_id));
  if (!sala) return;

  const mensaje = JSON.stringify(evento);
  for (const socket of sala) {
    if (socket.readyState !== WebSocket.OPEN) continue;
    if (evento.tipo === "tracking_closed") {
      // Primero se entrega la última posición y después se cierra el canal. No
      // quedan sockets privilegiados abiertos tras cancelar o finalizar el viaje.
      socket.send(mensaje, (error) => {
        if (!error) socket.close(1000, "tracking_cerrado");
      });
    } else {
      socket.send(mensaje);
    }
  }
}

function programarReintento() {
  if (detenido || reintento) return;
  reintento = setTimeout(() => {
    reintento = null;
    void conectarEscucha();
  }, 2_000);
  reintento.unref();
}

async function conectarEscucha({ inicial = false } = {}) {
  if (detenido) return;
  const cliente = new pg.Client({
    connectionString: config.databaseUrl,
    ssl: config.databaseSsl ? { rejectUnauthorized: false } : undefined,
    application_name: "llegate-realtime",
  });

  cliente.on("notification", (mensaje) => {
    if (mensaje.channel !== CANAL_TRACKING) return;
    try {
      const evento = JSON.parse(mensaje.payload);
      if (evento.tipo === "driver_location" || evento.tipo === "tracking_closed") {
        difundir(evento);
      }
    } catch {
      console.error("[realtime] notificación de tracking inválida");
    }
  });

  cliente.on("error", (error) => {
    console.error("[realtime] se perdió la escucha de PostgreSQL:", error.code ?? error.message);
    if (clienteEscucha === cliente) clienteEscucha = null;
    programarReintento();
  });

  cliente.on("end", () => {
    if (clienteEscucha === cliente) clienteEscucha = null;
    programarReintento();
  });

  try {
    await cliente.connect();
    if (detenido) {
      await cliente.end();
      return;
    }
    await cliente.query(`listen ${CANAL_TRACKING}`);
    clienteEscucha = cliente;
  } catch (error) {
    await cliente.end().catch(() => {});
    if (inicial) throw error;
    console.error("[realtime] no se pudo reconectar PostgreSQL:", error.code ?? error.message);
    programarReintento();
  }
}

function originPermitido(req) {
  const origin = req.headers.origin;
  if (!origin) return true; // Apps nativas no envían Origin.
  return config.corsOrigins.includes("*") || config.corsOrigins.includes(origin);
}

function responderUpgrade(socket, status, error) {
  if (socket.destroyed) return;
  const cuerpo = JSON.stringify({ error, mensaje: "No se pudo abrir el canal privado de tracking" });
  socket.write(
    `HTTP/1.1 ${status} ${status === 401 ? "Unauthorized" : status === 403 ? "Forbidden" : "Bad Request"}\r\n` +
      "Connection: close\r\n" +
      "Content-Type: application/json; charset=utf-8\r\n" +
      `Content-Length: ${Buffer.byteLength(cuerpo)}\r\n\r\n${cuerpo}`,
  );
  socket.destroy();
}

function protocolos(req) {
  return String(req.headers["sec-websocket-protocol"] ?? "")
    .split(",")
    .map((valor) => valor.trim())
    .filter(Boolean);
}

async function solicitarUpgrade(req, socket, head) {
  try {
    const url = new URL(req.url, "http://localhost");
    if (url.pathname !== REALTIME_PATH) {
      socket.destroy();
      return;
    }

    if (!originPermitido(req)) {
      responderUpgrade(socket, 403, "origen_no_permitido");
      return;
    }

    const ofrecidos = protocolos(req);
    const ticket = ofrecidos[1];
    if (
      ofrecidos.length !== 2
      || ofrecidos[0] !== REALTIME_PROTOCOL
      || !ticket
      || !/^[A-Za-z0-9_-]{20,128}$/.test(ticket)
    ) {
      responderUpgrade(socket, 400, "ticket_requerido");
      return;
    }

    // El ticket se envía como subprotocolo, no en la URL: queda fuera de los
    // access logs y del historial del navegador. Solo se consume su hash.
    const consumido = await rpc(
      "consumir_ticket_realtime",
      { p_ticket_hash: hashTicketRealtime(ticket) },
      { rol: "anon" },
    );
    if (!consumido?.ok) {
      responderUpgrade(socket, 401, "ticket_invalido");
      return;
    }

    // La instantánea se toma con la identidad del pasajero que emitió el ticket.
    // Se resuelve antes del 101 para no abrir un socket que no pueda reconciliarse.
    const snapshot = await rpc(
      "obtener_ubicacion_viaje",
      { p_viaje_id: consumido.viaje_id },
      { usuarioId: consumido.usuario_id },
    );
    if (!snapshot?.ok) {
      responderUpgrade(socket, 401, "ticket_invalido");
      return;
    }

    webSocketServer.handleUpgrade(req, socket, head, (ws) => {
      webSocketServer.emit("connection", ws, req, {
        viajeId: consumido.viaje_id,
        pasajeroId: consumido.usuario_id,
        snapshot,
      });
    });
  } catch (error) {
    console.error("[realtime] upgrade fallido:", error.code ?? error.message);
    responderUpgrade(socket, 500, "realtime_no_disponible");
  }
}

function aceptarConexion(ws, _req, contexto) {
  ws.isAlive = true;
  const clave = claveSala(contexto.viajeId, contexto.pasajeroId);
  const sala = salas.get(clave) ?? new Set();
  sala.add(ws);
  salas.set(clave, sala);

  ws.send(JSON.stringify({ tipo: "snapshot", ...contexto.snapshot }));
  ws.on("pong", () => {
    ws.isAlive = true;
  });
  ws.on("message", () => {
    // Canal de solo recepción. Evita que el pasajero inyecte ubicaciones u otros
    // eventos en una sala a la que sí pertenece.
    ws.close(1008, "Canal de solo recepción");
  });
  ws.on("close", () => {
    sala.delete(ws);
    if (sala.size === 0) salas.delete(clave);
  });
  ws.on("error", () => {
    // El evento close hará la limpieza; no se propagan errores del cliente al API.
  });
}

export async function instalarRealtime(server) {
  if (servidorHttp) throw new Error("Realtime ya está instalado en este proceso");
  detenido = false;
  servidorHttp = server;
  webSocketServer = new WebSocketServer({
    noServer: true,
    perMessageDeflate: false,
    maxPayload: 1_024,
    clientTracking: true,
    handleProtocols: (ofrecidos) => (ofrecidos.has(REALTIME_PROTOCOL) ? REALTIME_PROTOCOL : false),
  });
  webSocketServer.on("connection", aceptarConexion);
  server.on("upgrade", solicitarUpgrade);

  // LISTEN/NOTIFY no requiere Redis ni Supabase: todas las instancias que
  // escuchen la misma base reciben los commits de tracking en el orden de PostgreSQL.
  await conectarEscucha({ inicial: true });

  latido = setInterval(() => {
    for (const sala of salas.values()) {
      for (const ws of sala) {
        if (!ws.isAlive) {
          ws.terminate();
          continue;
        }
        ws.isAlive = false;
        if (ws.readyState === WebSocket.OPEN) ws.ping();
      }
    }
  }, LATIDO_MS);
  latido.unref();
}

export async function cerrarRealtime() {
  detenido = true;
  if (latido) clearInterval(latido);
  latido = null;
  if (reintento) clearTimeout(reintento);
  reintento = null;

  if (webSocketServer) {
    for (const ws of webSocketServer.clients) {
      ws.terminate();
    }
    await new Promise((resolver) => webSocketServer.close(resolver));
    webSocketServer = null;
  }
  salas.clear();

  if (clienteEscucha) {
    const cliente = clienteEscucha;
    clienteEscucha = null;
    await cliente.end().catch(() => {});
  }
  if (servidorHttp) servidorHttp.off("upgrade", solicitarUpgrade);
  servidorHttp = null;
}
