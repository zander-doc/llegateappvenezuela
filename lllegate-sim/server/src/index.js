import { app } from "./app.js";
import { config } from "./config.js";
import { cerrarPool } from "./db.js";
import { cerrarRealtime, instalarRealtime, urlRealtime } from "./realtime.js";
import { diagnosticoRemitente, numerosDelWaba, whatsappDisponible } from "./security/whatsapp.js";

// Un error de configuración en el remitente del OTP era invisible para quien
// solo ve el log; se resuelve imprimiendo al arrancar los números que Meta
// reconoce en el WABA.
async function revisarRemitenteOtp() {
  if (!whatsappDisponible()) return;

  const { wabaId, phoneId } = config.otp.whatsapp;
  if (!wabaId) {
    console.log("[otp] WHATSAPP_WABA_ID no está configurado; no se puede verificar el remitente.");
    return;
  }

  try {
    const numeros = await numerosDelWaba({ wabaId });
    console.log(diagnosticoRemitente({ phoneId, numeros }));
  } catch (error) {
    console.log(`[otp] no se pudieron leer los números del WABA: ${error.message}`);
  }
}

const server = app.listen(config.port, () => {
  console.log(`Llégate API escuchando en http://localhost:${config.port}`);
  void instalarRealtime(server)
    .then(() => {
      console.log(`Tracking WebSocket privado en ${urlRealtime()}`);
      revisarRemitenteOtp();
    })
    .catch((error) => {
      console.error("No se pudo iniciar el tracking WebSocket:", error.code ?? error.message);
      void apagar(1);
    });
});

let apagando = false;
async function apagar(codigo = 0) {
  if (apagando) return;
  apagando = true;
  await cerrarRealtime().catch((error) => {
    console.error("Error al cerrar el tracking WebSocket:", error.code ?? error.message);
  });
  server.close(async () => {
    await cerrarPool().catch((error) => {
      console.error("Error al cerrar PostgreSQL:", error.code ?? error.message);
    });
    process.exit(codigo);
  });
  // Un websocket que no responde no debe dejar vivo el proceso para siempre.
  setTimeout(() => process.exit(codigo), 10_000).unref();
}

for (const signal of ["SIGINT", "SIGTERM"]) {
  process.on(signal, () => void apagar());
}
