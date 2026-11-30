# ADR-0019: Corrección del envío MMI/USSD, Tigo Money y «Mis números»

**Estado:** aceptada · **Fecha:** 2026-11-29 · **Encargo:** «ACTUALIZACIÓN Y CORRECCIÓN OBLIGATORIA DE NEXORA» (secciones 1–11).
Sustituye en parte a ADR-0018 (motor de códigos).

## Problema observado (teléfono real, Samsung, dos SIM Tigo)
- Con `*594#` por la SIM 2, `#123#` y `*555#` por la SIM 1 aparecían a la vez dos avisos:
  - la hoja de Nexora decía «El operador no lo aceptó»;
  - el aviso de Samsung decía «Problema de conexión o código incorrecto de MMI».
- `*594#` a veces funcionaba y a veces no.

## Causas encontradas
Se revisaron el código de Nexora y el código fuente de Android (AOSP, `GsmCdmaPhone` y `GsmMmiCode`).

1. **Los menús USSD llegan como fallo.**
   - Antes, ADR-0018 enviaba todos los USSD con `TelephonyManager.sendUssdRequest`.
   - Cuando el operador contesta con un menú que pide elegir una opción, Android deja la sesión en `PENDING` («If it's a request, leave it PENDING so that it's cancelable», `GsmMmiCode.onUssdFinished`).
   - `GsmCdmaPhone.onMMIDone` devuelve `USSD_RETURN_SUCCESS` **solo** si el estado es `COMPLETE`; si no, `USSD_RETURN_FAILURE`.
   - `onReceiveUssdResponseFailed` no incluye el texto, así que el menú se pierde.
   - Por eso `*555#`, un menú según el Centro de ayuda de Tigo Honduras, no podía funcionar nunca por esa vía.
   - Lo mismo pasa con cualquier código cuya respuesta sea un menú, posiblemente `#123#`.
2. **Una sesión abierta bloquea las siguientes: es el fallo intermitente.**
   - `GsmCdmaPhone.handleUssdRequest` devuelve `USSD_RETURN_FAILURE` al instante si hay otra petición MMI pendiente (`mPendingMMIs.size() > 0`).
   - El menú del punto 1 queda abierto en la red hasta que esta lo cierra.
   - Mientras tanto, `*594#` y cualquier otro código fallan aunque estén bien. Pasado ese tiempo vuelven a funcionar.
   - Esto explica «a veces sí y a veces no», y por qué el botón «Reintentar» inmediato no servía.
3. **Nexora interpretaba mal el fallo.** Mostraba «El operador no lo aceptó» y culpaba al operador, cuando Android no da el motivo.
4. **Reintentos sin control.** «Reintentar» enviaba otra petición enseguida, que chocaba con la sesión todavía abierta, y no había protección contra la doble pulsación.
5. **Elección de SIM:**
   - Sin SIM elegida, la API usaba la SIM predeterminada de voz; con «preguntar siempre» no la hay y Android elegía otra.
   - Antes de Android 11, la búsqueda de la cuenta de Telecom podía elegir una cuenta que no era de SIM (SIP o VoIP).
6. **IMS/VoLTE (factor externo).**
   - Con VoLTE activo, Android intenta el USSD por IMS (USSI). Solo vuelve a la red clásica si el módem devuelve el error concreto `CS_FALLBACK`; cualquier otra excepción se trata como fallo.
   - Depende del operador y del firmware del fabricante. Nexora no puede cambiarlo y solo puede evitar la ruta frágil cuando no aporta nada.
7. **El aviso doble de Samsung.** Es el aviso propio de Samsung para el mismo fallo. Nexora no puede ocultarlo y no lo intenta.

**No eran la causa:**
- el formato del código: `#` se codifica bien en `tel:` con `Uri.fromParts`;
- los permisos: `CALL_PHONE` estaba concedido; si faltara, el error sería otro;
- el rol de app de teléfono: no es necesario para USSD.

## Decisión
- **Ruta por código (`CodeRouting`, puro y probado en JVM).**
  - `ServiceCode.inApp` marca los códigos de **respuesta única** verificados: `*594#`, `#594#` y `*129#`. Solo esos van por `sendUssdRequest` y su respuesta se ve en Nexora.
  - Todo lo demás va por **Telecom (`placeCall` con la cuenta de la SIM)**, igual que el marcador del sistema:
    - menús como `*555#` (Tigo Money);
    - `#123#` y `*120#`;
    - los códigos escritos a mano que no están en la biblioteca;
    - los servicios suplementarios.

    El sistema muestra la respuesta o el menú y deja contestar. Nexora no simula ni automatiza el menú.
  - En Ajustes, cada código USSD tiene el interruptor «Mostrar la respuesta en Nexora», desactivado por defecto.
- **Sin duplicados:**
  - una sola petición a la vez (`AtomicBoolean`);
  - el mismo código no se reenvía en 3 s (doble pulsación) y se informa con `Busy`;
  - no hay reintentos automáticos.
- **Después de un fallo:**
  - `UssdFailed` sustituye a «El operador no lo aceptó» y explica las causas posibles;
  - los botones «Abrir con el diálogo del sistema» y «Reintentar» esperan 4 s, con cuenta atrás visible, para que no choquen con la sesión que puede seguir abierta;
  - siempre se puede seguir usando el marcador.
- **Comprobaciones previas:**
  - modo avión o radio de la SIM apagada (`ServiceState.STATE_POWER_OFF`): devuelve `RadioOff` y no envía nada;
  - con dos SIM y sin predeterminada: devuelve `ChooseSim`, sin enviar por una SIM al azar.
- **Cuenta de Telecom:**
  - Android 11 o posterior: se usa `getSubscriptionId(handle)`;
  - antes: solo cuentas con `CAPABILITY_SIM_SUBSCRIPTION`.
- **Envío por el sistema:** Nexora muestra «Enviado por la SIM N. Android mostrará la respuesta del operador». No afirma que el servicio se abrió.
- **Tigo Money:**
  - favorito integrado de la biblioteca Tigo HN: `*555#`, categoría Finanzas, icono de dinero;
  - fuente: ayuda.tigo.com.hn;
  - le llega también a quien ya tenía la biblioteca guardada (`merge`);
  - se puede quitar de favoritos en Ajustes.
- **Marcador:**
  - El botón «Códigos» está en la fila del botón de llamar, bajo la columna izquierda del teclado (rejilla de 3 columnas). El de llamar no se mueve.
  - El panel se despliega hacia arriba desde ese botón, con una altura máxima del 62 % de la zona del marcador y desplazamiento propio.
  - Diseño:
    - cabecera compacta;
    - selector de SIM segmentado;
    - favoritos como accesos de dos en dos;
    - filas compactas con icono en un cuadrado tintado y el código alineado a la derecha;
    - el icono cambia a ✓ al elegir.
- **Mis números:**
  - Las acciones son una rejilla de anchos iguales, con el icono arriba y el texto en una línea. «Cambiar» ya no se parte letra a letra.
  - «Cambiar» está disponible siempre, también si el número lo leyó la SIM.
  - Validación con libphonenumber: sin prefijo se toma como número del país de la SIM (Honduras por defecto); con `+` se acepta cualquier país. Se guarda en E.164.
  - Se guarda el origen del número (`NumberOrigin`: escrito a mano, confirmado con el operador o leído de la SIM).
  - Lo guardado por el usuario manda sobre la lectura de la SIM. Si no coinciden, se avisa sin sobrescribir.
  - Cada SIM tiene su ranura y no se mezclan.

## Limitaciones reales
- Android no entrega a las apps el texto de un menú USSD ni deja contestarlo por la API. Por eso los menús van por el sistema, y Nexora no puede leer ni confirmar lo que pasa en ellos.
- No hay API pública para cerrar una sesión USSD que quedó abierta. Solo se puede esperar a que la red la cierre.
- Lo que pase con USSD por VoLTE (IMS/USSI) depende del operador y del firmware. Si falla, el sistema muestra su propio aviso.
- No se probó con red real: el emulador no tiene operador. Las pruebas en un Samsung con SIM Tigo quedan pendientes (ver la matriz de pruebas, sección 8).
