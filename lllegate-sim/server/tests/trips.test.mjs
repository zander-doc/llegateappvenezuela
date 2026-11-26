// Pruebas de integración para GET /trips/disponibles
import "./setup.mjs";
import assert from "node:assert/strict";
import { rmSync } from "node:fs";
import { join } from "node:path";
import test, { after, before } from "node:test";
import {
  aplicarMigraciones,
  iniciarPostgres,
  root,
} from "../../scripts/embedded-postgres.mjs";

const PUERTO_PG = 55435;
const PUERTO_API = 4398;
const BASE = "llegate_api_trips_test";
const DIR_DATOS = join(root, ".pg-data-trips-test");
const DIR_ALMACEN = join(root, ".storage-trips-test");
const URL_API = `http://127.0.0.1:${PUERTO_API}`;

process.env.DATABASE_URL = `postgres://postgres:postgres@localhost:${PUERTO_PG}/${BASE}`;
process.env.AUTH_JWT_SECRET = "secreto-jwt-de-pruebas";
process.env.OTP_SECRET = "pepper-otp-de-pruebas";
process.env.OTP_LOG_EN_DESARROLLO = "1";
process.env.OTP_MAX_POR_IP = "100";
process.env.PUBLIC_API_URL = URL_API;
process.env.STORAGE_DRIVER = "local";
process.env.STORAGE_LOCAL_DIR = DIR_ALMACEN;
process.env.NODE_ENV = "test";
// Las pruebas nunca deben enviar OTP reales, aunque exista un .env del proyecto.
process.env.WHATSAPP_TOKEN = "";
process.env.WHATSAPP_PHONE_ID = "";
process.env.TWILIO_ACCOUNT_SID = "";
process.env.TWILIO_AUTH_TOKEN = "";
process.env.TWILIO_FROM = "";

const PASAJERO = { id: "44444444-4444-4444-4444-444444444444", telefono: "+584144444444" };
const CONDUCTOR = { id: "55555555-5555-5555-5555-555555555555", telefono: "+584145555555" };
const PENDIENTE = { id: "66666666-6666-6666-6666-666666666666", telefono: "+584146666666" };

let pg;
let clienteSql;
let servidor;
let app;
let cerrarPool;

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
  try { datos = texto ? JSON.parse(texto) : null; } catch { datos = texto; }
  return { status: respuesta.status, cuerpo: datos, headers: respuesta.headers };
}

async function crearUsuariosDePrueba() {
  // auth.users es la identidad; su trigger crea el perfil público 1:1.
  await sql(
    `insert into auth.users (id, phone, phone_confirmed_at, raw_user_meta_data) values
       ($1, $2, now(), '{"nombre":"Pasajero Pruebas","rol":"cliente"}'),
       ($3, $4, now(), '{"nombre":"Conductor Pruebas","rol":"conductor"}'),
       ($5, $6, now(), '{"nombre":"Conductor Pendiente","rol":"conductor"}')`,
    [PASAJERO.id, PASAJERO.telefono, CONDUCTOR.id, CONDUCTOR.telefono, PENDIENTE.id, PENDIENTE.telefono],
  );
  await sql(
    `update public.usuarios
        set estado = 'Aragua', ciudad = 'Maracay', saldo_billetera = case id when $1 then 50 else 0 end
      where id in ($1, $2, $3)`,
    [CONDUCTOR.id, PASAJERO.id, PENDIENTE.id],
  );
  await sql(
    `insert into public.conductores_detalles (
       usuario_id, cedula, tipo_vehiculo, placa, marca, modelo, verificacion, estado
     ) values
       ($1, 'V12345678', 'moto', 'ABC123', 'Yamaha', 'YBR', 'aprobado', 'activo'),
       ($2, 'V12345679', 'moto', 'XYZ999', 'Honda', 'Wave', 'pendiente', 'activo')`,
    [CONDUCTOR.id, PENDIENTE.id],
  );
}

async function obtenerToken(telefono) {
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
    assert.equal(solicitud.cuerpo.canal, "log");
  } finally {
    console.log = original;
  }
  assert.ok(codigo, `No se capturó el OTP de ${telefono}`);
  const verificacion = await pedir("POST", "/auth/verify", {
    cuerpo: { telefono, token: codigo },
  });
  assert.equal(verificacion.status, 200, JSON.stringify(verificacion.cuerpo));
  return verificacion.cuerpo.access_token;
}

before(async () => {
  rmSync(DIR_ALMACEN, { recursive: true, force: true });
  const arranque = await iniciarPostgres({ puerto: PUERTO_PG, base: BASE, datos: DIR_DATOS });
  pg = arranque.pg;
  clienteSql = pg.getPgClient(BASE);
  await clienteSql.connect();
  await aplicarMigraciones(clienteSql);
  await crearUsuariosDePrueba();

  // config.js captura DATABASE_URL al importarse: la app debe cargarse después
  // de apuntar las pruebas al clúster embebido, nunca antes por un import estático.
  ({ app } = await import("../src/app.js"));
  ({ cerrarPool } = await import("../src/db.js"));
  servidor = await new Promise((resolver) => {
    const s = app.listen(PUERTO_API, "127.0.0.1", () => resolver(s));
  });
});

after(async () => {
  if (cerrarPool) await cerrarPool().catch(() => {});
  if (servidor) {
    const cierre = new Promise((resolver) => servidor.close(resolver));
    servidor.closeAllConnections?.();
    await cierre;
  }
  if (clienteSql) await clienteSql.end().catch(() => {});
  if (pg) await pg.stop().catch(() => {});
  rmSync(DIR_ALMACEN, { recursive: true, force: true });
  // En Windows el proceso PostgreSQL puede soltar el disco unos milisegundos
  // después de stop(); no confundir ese retraso con un fallo de las pruebas.
  rmSync(DIR_DATOS, { recursive: true, force: true, maxRetries: 10, retryDelay: 250 });
});

test("conductor verificado puede ver viajes disponibles", async () => {
  const tokenPasajero = await obtenerToken(PASAJERO.telefono);
  assert.ok(tokenPasajero, "debe obtener token de pasajero");

  const viaje = await pedir("POST", "/trips", {
    token: tokenPasajero,
    cuerpo: {
      origen: "Av. Bolivar Este, Maracay",
      destino: "Centro de Maracay",
      precio_usd: "4.00",
      distancia_km: "3.5",
      metodo_pago: "efectivo",
    },
  });
  assert.equal(viaje.status, 201, JSON.stringify(viaje.cuerpo));
  const viajeId = viaje.cuerpo.viaje.id;

  const tokenConductor = await obtenerToken(CONDUCTOR.telefono);
  assert.ok(tokenConductor, "debe obtener token de conductor");

  const respuesta = await pedir("GET", "/trips/disponibles", {
    token: tokenConductor,
  });
  assert.equal(respuesta.status, 200, JSON.stringify(respuesta.cuerpo));
  assert.ok(respuesta.cuerpo.ok);
  assert(Array.isArray(respuesta.cuerpo.viajes));
  assert(
    respuesta.cuerpo.viajes.some((v) => v.id === viajeId),
    "el viaje creado debe aparecer en disponibles",
  );
});

test("pasajero no puede ver viajes disponibles", async () => {
  const tokenPasajero = await obtenerToken(PASAJERO.telefono);
  assert.ok(tokenPasajero);

  const respuesta = await pedir("GET", "/trips/disponibles", {
    token: tokenPasajero,
  });
  assert.equal(respuesta.status, 403, JSON.stringify(respuesta.cuerpo));
});

test("conductor no verificado no puede ver viajes disponibles", async () => {
  const token = await obtenerToken(PENDIENTE.telefono);
  assert.ok(token);

  const respuesta = await pedir("GET", "/trips/disponibles", { token });
  assert.equal(respuesta.status, 403, JSON.stringify(respuesta.cuerpo));
});