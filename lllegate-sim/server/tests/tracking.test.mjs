// Integración del tracking contra PostgreSQL real: HTTP, RLS y WebSocket privado.
import "./setup.mjs";
import assert from "node:assert/strict";
import { rmSync } from "node:fs";
import { join } from "node:path";
import test, { after, before, beforeEach } from "node:test";
import { WebSocket } from "ws";
import {
  aplicarMigraciones,
  iniciarPostgres,
  listarMigraciones,
  root,
} from "../../scripts/embedded-postgres.mjs";

const PUERTO_PG = 55437;
const PUERTO_API = 4400;
const BASE = "llegate_tracking_test";
const DIR_DATOS = join(root, ".pg-data-tracking-test");
const DIR_ALMACEN = join(root, ".storage-tracking-test");
const URL_API = `http://127.0.0.1:${PUERTO_API}`;
const URL_WS = `ws://127.0.0.1:${PUERTO_API}/realtime`;
const PROTOCOLO = "llegate-realtime-v1";
const MIGRACION = "20261126120000_llegate_tracking_tiempo_real.sql";

const PASAJERO = { id: "77777777-7777-7777-7777-777777777777", telefono: "+584147777701" };
const CONDUCTOR = { id: "88888888-8888-8888-8888-888888888888", telefono: "+584147777702" };
const CONDUCTOR_2 = { id: "aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa", telefono: "+584147777704" };
const AJENO = { id: "99999999-9999-9999-9999-999999999999", telefono: "+584147777703" };

process.env.DATABASE_URL = `postgres://postgres:postgres@localhost:${PUERTO_PG}/${BASE}`;
process.env.AUTH_JWT_SECRET = "secreto-jwt-tracking-de-pruebas";
process.env.OTP_SECRET = "pepper-otp-tracking-de-pruebas";
process.env.OTP_LOG_EN_DESARROLLO = "1";
process.env.OTP_MAX_POR_IP = "100";
process.env.PUBLIC_API_URL = URL_API;
process.env.STORAGE_DRIVER = "local";
process.env.STORAGE_LOCAL_DIR = DIR_ALMACEN;
process.env.NODE_ENV = "test";

let pg;
let clienteSql;
let servidor;
let app;
let cerrarPool;
let cerrarRealtime;
let instalarRealtime;
let enSesion;
let tokenPasajero;
let tokenConductor;
let tokenConductor2;
let tokenAjeno;

async function sql(consulta, parametros = []) {
  return (await clienteSql.query(consulta, parametros)).rows;
}

async function pedir(metodo, ruta, { cuerpo, token, headers = {} } = {}) {
  const respuesta = await fetch(`${URL_API}${ruta}`, {
    method: metodo,
    headers: {
      ...(cuerpo === undefined ? {} : { "content-type": "application/json" }),
      ...(token ? { authorization: `Bearer ${token}` } : {}),
      ...headers,
    },
    body: cuerpo === undefined ? undefined : JSON.stringify(cuerpo),
  });
  const texto = await respuesta.text();
  let datos = null;
  try {
    datos = texto ? JSON.parse(texto) : null;
  } catch {
    datos = texto;
  }
  return { status: respuesta.status, cuerpo: datos, headers: respuesta.headers };
}

async function entrar(telefono) {
  let codigo = null;
  const original = console.log;
  console.log = (mensaje, ...resto) => {
    const texto = [mensaje, ...resto].map(String).join(" ");
    const encontrado = texto.match(/^\[otp\] (\+\d+): (\d{6})$/);
    if (encontrado?.[1] === telefono) {
      codigo = encontrado[2];
      return;
    }
    original(mensaje, ...resto);
  };
  try {
    const solicitud = await pedir("POST", "/auth/otp", { cuerpo: { telefono } });
    assert.equal(solicitud.status, 202, JSON.stringify(solicitud.cuerpo));
  } finally {
    console.log = original;
  }
  assert.ok(codigo, `No se capturó el OTP de ${telefono}`);
  const verificacion = await pedir("POST", "/auth/verify", { cuerpo: { telefono, token: codigo } });
  assert.equal(verificacion.status, 200, JSON.stringify(verificacion.cuerpo));
  return verificacion.cuerpo.access_token;
}

async function crearViaje({ activar = false, coordenadas = false, conductorToken = tokenConductor } = {}) {
  const creacion = await pedir("POST", "/trips", {
    token: tokenPasajero,
    cuerpo: {
      origen: "Av. Bolívar, Maracay",
      destino: "Centro de Maracay",
      precio_usd: 5,
      metodo_pago: "efectivo",
      ...(coordenadas
        ? { origen_lat: 10.25, origen_lng: -67.58, destino_lat: 10.244, destino_lng: -67.595 }
        : {}),
    },
  });
  assert.equal(creacion.status, 201, JSON.stringify(creacion.cuerpo));
  const id = creacion.cuerpo.viaje.id;
  if (!activar) return { id, viaje: creacion.cuerpo.viaje };

  const aceptado = await pedir("POST", `/trips/${id}/aceptar`, { token: conductorToken });
  assert.equal(aceptado.status, 200, JSON.stringify(aceptado.cuerpo));
  const iniciado = await pedir("POST", `/trips/${id}/iniciar`, { token: conductorToken });
  assert.equal(iniciado.status, 200, JSON.stringify(iniciado.cuerpo));
  return { id, viaje: creacion.cuerpo.viaje };
}

function punto(viajeId, secuencia, cambios = {}) {
  return {
    viajeId,
    secuencia,
    cuerpo: {
      lat: 10.25 + secuencia / 100_000,
      lng: -67.58 - secuencia / 100_000,
      secuencia,
      capturado_en: new Date().toISOString(),
      ...cambios,
    },
  };
}

async function publicar({ viajeId, secuencia, cuerpo, token = tokenConductor }) {
  return pedir("POST", `/trips/${viajeId}/ubicacion`, { token, cuerpo });
}

function observarSocket(ws) {
  const eventos = [];
  const esperas = [];
  ws.on("message", (datos) => {
    const evento = JSON.parse(datos.toString());
    eventos.push(evento);
    for (const espera of [...esperas]) {
      if (espera.tipo !== evento.tipo) continue;
      esperas.splice(esperas.indexOf(espera), 1);
      clearTimeout(espera.timer);
      espera.resolver(evento);
    }
  });
  return {
    eventos,
    esperar(tipo, timeoutMs = 5_000) {
      const existente = eventos.find((evento) => evento.tipo === tipo);
      if (existente) return Promise.resolve(existente);
      return new Promise((resolver, rechazar) => {
        const espera = { tipo, resolver, timer: null };
        espera.timer = setTimeout(() => {
          const indice = esperas.indexOf(espera);
          if (indice >= 0) esperas.splice(indice, 1);
          rechazar(new Error(`No llegó el evento ${tipo}`));
        }, timeoutMs);
        esperas.push(espera);
      });
    },
  };
}

async function esperarCierreSocket(ws, timeoutMs = 5_000) {
  if (ws.readyState === WebSocket.CLOSED) {
    throw new Error("El canal ya estaba cerrado antes de observar su cierre");
  }
  return new Promise((resolver, rechazar) => {
    const timer = setTimeout(() => {
      ws.off("close", onClose);
      rechazar(new Error("El canal no se cerró al terminar el viaje"));
    }, timeoutMs);
    function onClose(code, reason) {
      clearTimeout(timer);
      resolver({ code, reason: reason.toString() });
    }
    ws.once("close", onClose);
  });
}

async function abrirCanal(ticket, { headers = {}, protocolos = [PROTOCOLO, ticket] } = {}) {
  const ws = new WebSocket(URL_WS, protocolos, { headers });
  ws.on("error", () => {});
  const observador = observarSocket(ws);
  await new Promise((resolver, rechazar) => {
    const timer = setTimeout(() => {
      ws.terminate();
      rechazar(new Error("El WebSocket no abrió"));
    }, 5_000);
    ws.once("open", () => {
      clearTimeout(timer);
      resolver();
    });
    ws.once("error", (error) => {
      clearTimeout(timer);
      rechazar(error);
    });
  });
  await observador.esperar("snapshot");
  return { ws, ...observador };
}

function intentarConexion(ticket, { headers = {}, protocolos = [PROTOCOLO, ticket] } = {}) {
  return new Promise((resolver) => {
    const ws = new WebSocket(URL_WS, protocolos, { headers });
    let terminado = false;
    const terminar = (resultado) => {
      if (terminado) return;
      terminado = true;
      clearTimeout(timer);
      ws.terminate();
      resolver(resultado);
    };
    const timer = setTimeout(() => terminar({ error: "timeout" }), 5_000);
    ws.on("error", () => {});
    ws.once("unexpected-response", (_req, respuesta) => {
      respuesta.resume();
      terminar({ status: respuesta.statusCode });
    });
    ws.once("open", () => terminar({ status: 101 }));
  });
}

before(async () => {
  rmSync(DIR_ALMACEN, { recursive: true, force: true });
  const arranque = await iniciarPostgres({ puerto: PUERTO_PG, base: BASE, datos: DIR_DATOS });
  pg = arranque.pg;
  clienteSql = pg.getPgClient(BASE);
  await clienteSql.connect();
  await aplicarMigraciones(clienteSql);

  // La migración debe poder reejecutarse sobre el esquema recién creado.
  await aplicarMigraciones(clienteSql, [MIGRACION]);
  await aplicarMigraciones(clienteSql, [MIGRACION]);

  await sql(
    `insert into auth.users (id, phone, phone_confirmed_at, raw_user_meta_data) values
       ($1, $2, now(), '{"nombre":"Pasajero Tracking","rol":"cliente"}'),
       ($3, $4, now(), '{"nombre":"Conductor Tracking","rol":"conductor"}'),
       ($5, $6, now(), '{"nombre":"Usuario Ajeno","rol":"cliente"}'),
       ($7, $8, now(), '{"nombre":"Segundo Conductor Tracking","rol":"conductor"}')`,
    [
      PASAJERO.id,
      PASAJERO.telefono,
      CONDUCTOR.id,
      CONDUCTOR.telefono,
      AJENO.id,
      AJENO.telefono,
      CONDUCTOR_2.id,
      CONDUCTOR_2.telefono,
    ],
  );
  await sql("update public.usuarios set saldo_billetera = 50 where id in ($1, $2)", [CONDUCTOR.id, CONDUCTOR_2.id]);
  await sql(
    `insert into public.conductores_detalles (
       usuario_id, cedula, tipo_vehiculo, placa, marca, modelo,
       cedula_url, licencia_url, certificado_medico_url, verificacion, estado
     ) values ($1, 'V12345678', 'moto', 'TRK001', 'Yamaha', 'YBR',
               '/pruebas/cedula.jpg', '/pruebas/licencia.jpg', '/pruebas/certificado.jpg',
               'aprobado', 'activo'),
              ($2, 'V12345679', 'moto', 'TRK002', 'Yamaha', 'YBR',
               '/pruebas/cedula-2.jpg', '/pruebas/licencia-2.jpg', '/pruebas/certificado-2.jpg',
               'aprobado', 'activo')`,
    [CONDUCTOR.id, CONDUCTOR_2.id],
  );

  ({ app } = await import("../src/app.js"));
  ({ cerrarPool, enSesion } = await import("../src/db.js"));
  ({ cerrarRealtime, instalarRealtime } = await import("../src/realtime.js"));
  servidor = await new Promise((resolver) => {
    const actual = app.listen(PUERTO_API, "127.0.0.1", () => resolver(actual));
  });
  await instalarRealtime(servidor);

  tokenPasajero = await entrar(PASAJERO.telefono);
  tokenConductor = await entrar(CONDUCTOR.telefono);
  tokenConductor2 = await entrar(CONDUCTOR_2.telefono);
  tokenAjeno = await entrar(AJENO.telefono);
});

beforeEach(async () => {
  // El dominio permite un solo viaje activo por conductor. Cerramos el viaje
  // anterior por la API real para aislar los casos sin falsear ese invariante.
  const activos = await sql(
    "select id, conductor_id from public.viajes where conductor_id in ($1, $2) and estado in ('aceptado', 'en_curso')",
    [CONDUCTOR.id, CONDUCTOR_2.id],
  );
  for (const viaje of activos) {
    const token = viaje.conductor_id === CONDUCTOR.id ? tokenConductor : tokenConductor2;
    const cierre = await pedir("POST", `/trips/${viaje.id}/finalizar`, { token });
    assert.equal(cierre.status, 200, JSON.stringify(cierre.cuerpo));
  }
});

after(async () => {
  if (cerrarRealtime) await cerrarRealtime().catch(() => {});
  if (servidor) {
    const cierre = new Promise((resolver) => servidor.close(resolver));
    servidor.closeAllConnections?.();
    await cierre;
  }
  if (cerrarPool) await cerrarPool().catch(() => {});
  if (clienteSql) await clienteSql.end().catch(() => {});
  if (pg) await pg.stop().catch(() => {});
  rmSync(DIR_ALMACEN, { recursive: true, force: true });
  // PostgreSQL puede tardar unos milisegundos en soltar archivos en Windows.
  rmSync(DIR_DATOS, { recursive: true, force: true, maxRetries: 10, retryDelay: 250 });
});

test("guarda coordenadas WGS84 canónicas y exige rol, participante y estado activo", async () => {
  const { id, viaje } = await crearViaje({ coordenadas: true });
  assert.equal(viaje.origen_lat, 10.25);
  assert.equal(viaje.origen_lng, -67.58);
  assert.equal(viaje.destino_lat, 10.244);
  assert.equal(viaje.destino_lng, -67.595);
  const [persistido] = await sql(
    "select origen_lat, origen_lng, destino_lat, destino_lng from public.viajes where id = $1",
    [id],
  );
  assert.deepEqual(persistido, {
    origen_lat: 10.25,
    origen_lng: -67.58,
    destino_lat: 10.244,
    destino_lng: -67.595,
  });

  const coordenadaIncompleta = await pedir("POST", "/trips", {
    token: tokenPasajero,
    cuerpo: { origen: "Casa", destino: "Trabajo", precio_usd: 5, origen_lat: 10.25 },
  });
  assert.equal(coordenadaIncompleta.status, 422);

  const sinSesion = await pedir("GET", `/trips/${id}/ubicacion`);
  assert.equal(sinSesion.status, 401);

  const pendiente = punto(id, 1);
  const antesDeAceptar = await publicar(pendiente);
  assert.equal(antesDeAceptar.status, 403);
  assert.equal(antesDeAceptar.cuerpo.error, "no_autorizado");
  const ticketPendiente = await pedir("POST", `/trips/${id}/realtime-ticket`, { token: tokenPasajero });
  assert.equal(ticketPendiente.status, 409);

  const aceptado = await pedir("POST", `/trips/${id}/aceptar`, { token: tokenConductor });
  assert.equal(aceptado.status, 200);
  const enAceptado = await publicar(punto(id, 1));
  assert.equal(enAceptado.status, 201, JSON.stringify(enAceptado.cuerpo));
  const iniciado = await pedir("POST", `/trips/${id}/iniciar`, { token: tokenConductor });
  assert.equal(iniciado.status, 200);

  const pasajeroPublica = await pedir("POST", `/trips/${id}/ubicacion`, {
    token: tokenPasajero,
    cuerpo: punto(id, 2).cuerpo,
  });
  assert.equal(pasajeroPublica.status, 403);
  const ajeno = await pedir("GET", `/trips/${id}/ubicacion`, { token: tokenAjeno });
  assert.equal(ajeno.status, 404);

  for (const cambios of [
    { lat: 91 },
    { secuencia: 0 },
    { capturado_en: "2026-11-26T10:00:00" },
    { latitude: 10.25, lat: undefined },
  ]) {
    const invalido = await publicar(punto(id, 2, cambios));
    assert.equal(invalido.status, 422, JSON.stringify(invalido.cuerpo));
  }
});

test("serializa secuencia, acepta reintentos idempotentes y rechaza datos obsoletos o no frescos", async () => {
  const { id } = await crearViaje({ activar: true });
  const sinReferencia = await publicar(
    punto(id, 1, { capturado_en: new Date(Date.now() - 181_000).toISOString() }),
  );
  assert.equal(sinReferencia.status, 400);
  assert.equal(sinReferencia.cuerpo.mensaje, "UBICACION_NO_FRESCA");

  const primero = punto(id, 1);
  const nueva = await publicar(primero);
  assert.equal(nueva.status, 201, JSON.stringify(nueva.cuerpo));
  assert.equal(nueva.cuerpo.idempotente, false);

  const repetida = await publicar(primero);
  assert.equal(repetida.status, 200);
  assert.equal(repetida.cuerpo.idempotente, true);
  assert.deepEqual(repetida.cuerpo.ubicacion, nueva.cuerpo.ubicacion);
  assert.equal((await sql("select count(*)::int as n from public.viaje_historial_ubicacion where viaje_id = $1", [id]))[0].n, 1);

  const conflicto = await publicar(punto(id, 1, { lat: 10.26 }));
  assert.equal(conflicto.status, 409);
  assert.equal(conflicto.cuerpo.error, "secuencia_conflictiva");

  const tercera = punto(id, 3, { capturado_en: new Date(Date.now() + 20).toISOString() });
  const simultaneas = await Promise.all(Array.from({ length: 4 }, () => publicar(tercera)));
  assert.deepEqual(simultaneas.map((respuesta) => respuesta.status).sort(), [200, 200, 200, 201]);
  assert.equal(simultaneas.filter((respuesta) => respuesta.cuerpo.idempotente).length, 3);
  for (const respuesta of simultaneas) {
    assert.deepEqual(respuesta.cuerpo.ubicacion, simultaneas[0].cuerpo.ubicacion);
  }
  const obsoleta = await publicar(punto(id, 2));
  assert.equal(obsoleta.status, 409);
  assert.equal(obsoleta.cuerpo.error, "secuencia_obsoleta");
  const reintentoAntiguo = await publicar(primero);
  assert.equal(reintentoAntiguo.status, 200);
  assert.equal(reintentoAntiguo.cuerpo.ubicacion_actual.secuencia, 3);

  const vieja = await publicar(punto(id, 4, { capturado_en: new Date(Date.now() - 181_000).toISOString() }));
  assert.equal(vieja.status, 409);
  assert.equal(vieja.cuerpo.error, "captura_obsoleta");
  const futura = await publicar(punto(id, 4, { capturado_en: new Date(Date.now() + 60_000).toISOString() }));
  assert.equal(futura.status, 400);
  const capturaAnterior = await publicar(
    punto(id, 4, { capturado_en: new Date(Date.now() - 1_000).toISOString() }),
  );
  assert.equal(capturaAnterior.status, 409);
  assert.equal(capturaAnterior.cuerpo.error, "captura_obsoleta");

  const reconciliacion = await pedir("GET", `/trips/${id}/ubicacion`, { token: tokenPasajero });
  assert.equal(reconciliacion.status, 200);
  assert.equal(reconciliacion.cuerpo.activo, true);
  assert.equal(reconciliacion.cuerpo.fresca, true);
  assert.equal(reconciliacion.cuerpo.ubicacion.secuencia, 3);
  assert.equal(reconciliacion.cuerpo.ubicacion.lat, tercera.cuerpo.lat);

  await sql(
    `update public.viaje_ultima_ubicacion
        set capturado_en = now() - interval '1 minute',
            recibido_en = now() - interval '16 seconds',
            actualizado_en = now() - interval '16 seconds'
      where viaje_id = $1`,
    [id],
  );
  const viejaLectura = await pedir("GET", `/trips/${id}/ubicacion`, { token: tokenPasajero });
  assert.equal(viejaLectura.cuerpo.fresca, false);
  assert.ok(viejaLectura.cuerpo.antiguedad_ms >= 15_000);

  // Reejecutar la migración con datos no borra ni duplica el historial.
  await aplicarMigraciones(clienteSql, [MIGRACION]);
  const [historial] = await sql(
    "select count(*)::int as n from public.viaje_historial_ubicacion where viaje_id = $1",
    [id],
  );
  assert.equal(historial.n, 2);
});

test("RLS niega telemetría directa y la RPC funciona con el rol authenticated", async () => {
  const { id } = await crearViaje({ activar: true });
  for (const tabla of ["viaje_ultima_ubicacion", "viaje_historial_ubicacion", "viaje_tickets_realtime"]) {
    await assert.rejects(
      enSesion({ usuarioId: PASAJERO.id }, async (client) => {
        await client.query("set local role authenticated");
        return client.query(`select * from public.${tabla}`);
      }),
      (error) => error.code === "42501",
      `${tabla} no debe ser legible directamente`,
    );
  }

  const ubicacion = punto(id, 1).cuerpo;
  const resultado = await enSesion({ usuarioId: CONDUCTOR.id }, async (client) => {
    await client.query("set local role authenticated");
    const { rows } = await client.query(
      "select public.registrar_ubicacion_viaje($1, $2, $3, $4, $5) as resultado",
      [id, ubicacion.lat, ubicacion.lng, ubicacion.secuencia, ubicacion.capturado_en],
    );
    return rows[0].resultado;
  });
  assert.equal(resultado.ok, true);
  assert.equal(resultado.idempotente, false);
  const lectura = await pedir("GET", `/trips/${id}/ubicacion`, { token: tokenPasajero });
  assert.equal(lectura.cuerpo.ubicacion.secuencia, 1);
});

test("emite driver_location por WebSocket privado y reconcilia por HTTP", async () => {
  const { id } = await crearViaje({ activar: true });
  const ticketConductor = await pedir("POST", `/trips/${id}/realtime-ticket`, { token: tokenConductor });
  assert.equal(ticketConductor.status, 403);

  const ticket = await pedir("POST", `/trips/${id}/realtime-ticket`, { token: tokenPasajero });
  assert.equal(ticket.status, 200, JSON.stringify(ticket.cuerpo));
  assert.equal(ticket.headers.get("cache-control"), "no-store");
  assert.match(ticket.cuerpo.ticket, /^[A-Za-z0-9_-]{43}$/);
  assert.equal(ticket.cuerpo.ws_url, URL_WS);
  assert.equal(ticket.cuerpo.protocolo, PROTOCOLO);
  assert.equal(ticket.cuerpo.ttl_segundos, 30);
  assert.ok(!ticket.cuerpo.ws_url.includes(ticket.cuerpo.ticket));

  const canal = await abrirCanal(ticket.cuerpo.ticket);
  try {
    assert.equal(canal.eventos[0].tipo, "snapshot");
    assert.equal(canal.eventos[0].viaje_id, id);
    const eventoPromesa = canal.esperar("driver_location");
    const publicado = await publicar(punto(id, 1));
    assert.equal(publicado.status, 201);
    const evento = await eventoPromesa;
    assert.equal(evento.tipo, "driver_location");
    assert.equal(evento.viaje_id, id);
    assert.deepEqual(evento.ubicacion, publicado.cuerpo.ubicacion);

    const reconciliacion = await pedir("GET", `/trips/${id}/ubicacion`, { token: tokenPasajero });
    assert.deepEqual(reconciliacion.cuerpo.ubicacion, evento.ubicacion);

    const reutilizado = await intentarConexion(ticket.cuerpo.ticket);
    assert.equal(reutilizado.status, 401);
    const [usado] = await sql("select usado_en from public.viaje_tickets_realtime where ticket_hash = $1", [
      // El hash se calcula igual que en el servidor, sin registrar el ticket.
      (await import("../src/realtime.js")).hashTicketRealtime(ticket.cuerpo.ticket),
    ]);
    assert.ok(usado.usado_en);

    const vencido = await pedir("POST", `/trips/${id}/realtime-ticket`, { token: tokenPasajero });
    await sql(
      `update public.viaje_tickets_realtime
          set creado_en = now() - interval '31 seconds', expira_en = now() - interval '1 second'
        where ticket_hash = $1`,
      [(await import("../src/realtime.js")).hashTicketRealtime(vencido.cuerpo.ticket)],
    );
    assert.equal((await intentarConexion(vencido.cuerpo.ticket)).status, 401);

    const sinProtocolo = await pedir("POST", `/trips/${id}/realtime-ticket`, { token: tokenPasajero });
    assert.equal((await intentarConexion(sinProtocolo.cuerpo.ticket, { protocolos: [] })).status, 400);

    const conOrigen = await pedir("POST", `/trips/${id}/realtime-ticket`, { token: tokenPasajero });
    assert.equal(
      (await intentarConexion(conOrigen.cuerpo.ticket, { headers: { origin: "https://ajeno.example" } })).status,
      403,
    );
    // El origen rechazado no quema el ticket.
    const canalPermitido = await abrirCanal(conOrigen.cuerpo.ticket);
    canalPermitido.ws.close();
  } finally {
    canal.ws.close();
  }
});

test("aisla salas por viaje aunque el mismo pasajero tenga dos canales", async () => {
  const primero = await crearViaje({ activar: true });
  const segundo = await crearViaje({ activar: true, conductorToken: tokenConductor2 });
  const ticketUno = await pedir("POST", `/trips/${primero.id}/realtime-ticket`, { token: tokenPasajero });
  const ticketDos = await pedir("POST", `/trips/${segundo.id}/realtime-ticket`, { token: tokenPasajero });
  const canalUno = await abrirCanal(ticketUno.cuerpo.ticket);
  const canalDos = await abrirCanal(ticketDos.cuerpo.ticket);
  try {
    const evento = canalUno.esperar("driver_location");
    await publicar(punto(primero.id, 1));
    await evento;
    assert.equal(canalUno.eventos.filter((item) => item.tipo === "driver_location").length, 1);
    assert.equal(canalDos.eventos.filter((item) => item.tipo === "driver_location").length, 0);
  } finally {
    canalUno.ws.close();
    canalDos.ws.close();
  }
});

test("emite tracking_closed al finalizar o cancelar y bloquea nuevas ubicaciones", async () => {
  const final = await crearViaje({ activar: true });
  const ticketFinal = await pedir("POST", `/trips/${final.id}/realtime-ticket`, { token: tokenPasajero });
  const canalFinal = await abrirCanal(ticketFinal.cuerpo.ticket);
  try {
    await publicar(punto(final.id, 1));
    await canalFinal.esperar("driver_location");
    const cierre = canalFinal.esperar("tracking_closed");
    const cierreSocket = esperarCierreSocket(canalFinal.ws);
    const fin = await pedir("POST", `/trips/${final.id}/finalizar`, { token: tokenConductor });
    assert.equal(fin.status, 200, JSON.stringify(fin.cuerpo));
    const evento = await cierre;
    assert.equal(evento.tipo, "tracking_closed");
    assert.equal(evento.estado, "finalizado");
    assert.equal(evento.ultima_ubicacion.secuencia, 1);
    assert.deepEqual(await cierreSocket, { code: 1000, reason: "tracking_cerrado" });

    const lectura = await pedir("GET", `/trips/${final.id}/ubicacion`, { token: tokenPasajero });
    assert.equal(lectura.cuerpo.activo, false);
    assert.equal(lectura.cuerpo.fresca, false);
    assert.equal(lectura.cuerpo.estado, "finalizado");
    assert.ok(lectura.cuerpo.cerrado_en);
    assert.equal((await publicar(punto(final.id, 2))).status, 409);
    assert.equal(
      (await pedir("POST", `/trips/${final.id}/realtime-ticket`, { token: tokenPasajero })).status,
      409,
    );
  } finally {
    canalFinal.ws.close();
  }

  const cancelado = await crearViaje({ activar: true });
  const ticketCancelado = await pedir("POST", `/trips/${cancelado.id}/realtime-ticket`, {
    token: tokenPasajero,
  });
  const canalCancelado = await abrirCanal(ticketCancelado.cuerpo.ticket);
  try {
    await publicar(punto(cancelado.id, 1));
    await canalCancelado.esperar("driver_location");
    const cierre = canalCancelado.esperar("tracking_closed");
    const cierreSocket = esperarCierreSocket(canalCancelado.ws);
    const cancelacion = await pedir("POST", `/trips/${cancelado.id}/cancelar`, {
      token: tokenPasajero,
      cuerpo: { motivo: "Cambio de planes" },
    });
    assert.equal(cancelacion.status, 200, JSON.stringify(cancelacion.cuerpo));
    const evento = await cierre;
    assert.equal(evento.estado, "cancelado");
    assert.equal(evento.ultima_ubicacion.secuencia, 1);
    assert.deepEqual(await cierreSocket, { code: 1000, reason: "tracking_cerrado" });
    const lectura = await pedir("GET", `/trips/${cancelado.id}/ubicacion`, { token: tokenPasajero });
    assert.equal(lectura.cuerpo.activo, false);
    assert.equal(lectura.cuerpo.estado, "cancelado");
  } finally {
    canalCancelado.ws.close();
  }
});
