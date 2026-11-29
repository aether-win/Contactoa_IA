# ADR-0015: Visualización de llamadas entrantes (3 modos) y tono propio

**Estado:** aceptada; modifica ADR-0014 (`IN_CALL_SERVICE_RINGING` pasa a `true`) · **Fecha:** 2026-11-29 · **Encargo:** «PROMPT MAESTRO — expansión de llamadas, notificaciones y contactos» y mensaje del titular («cambiar el tono de llamada y de mensaje… desde un archivo… con botón de play»).

## Contexto
El titular quiere elegir, como en su Samsung, cómo aparece una llamada entrante mientras usa el teléfono: **pantalla completa**, **ventana emergente pequeña** o **mini ventana** (cápsula arriba). Las capturas de Samsung se usaron solo como referencia de función y distribución; el diseño es propio.

Restricciones reales de Android:
- Con el teléfono **bloqueado** o la pantalla apagada, la única forma fiable de mostrar la llamada es la actividad a pantalla completa (intención de pantalla completa). Así se hace siempre, con cualquier modo.
- Una ventana que se vea **sobre otras apps sin taparlas** solo es posible con una ventana `TYPE_APPLICATION_OVERLAY`, que requiere el permiso especial «Mostrar sobre otras aplicaciones» (`SYSTEM_ALERT_WINDOW`, lo concede el usuario). La alternativa sin permiso es el aviso emergente de notificación del sistema (`CallStyle`), cuyo aspecto decide el fabricante.
- `InCallService` está exento de las restricciones de abrir actividades en segundo plano: puede abrir la pantalla completa directamente.
- Para usar un **tono elegido en Nexora** (también desde un archivo), Android exige que la app de teléfono declare `IN_CALL_SERVICE_RINGING = true` y lo reproduzca ella. Cambiar el tono global de Android exigiría `WRITE_SETTINGS` y afectaría a otras apps: se descarta.

## Decisión
- **Ajuste `IncomingCallStyle`** (`FullScreen` de serie, `Popup`, `Mini`) en DataStore, con selector visual propio (tres tarjetas con dibujo, nombre, descripción y radio) en *Ajustes → Ajustes de llamadas → Visualización de llamadas entrantes*.
- **`NexoraInCallService.presentIncoming`:**
  - bloqueado / pantalla apagada → pantalla completa + notificación con intención de pantalla completa;
  - `FullScreen`, otra llamada en curso o la pantalla de llamada ya abierta → `InCallActivity` + notificación discreta;
  - `Popup`/`Mini` con permiso → ventana flotante de Nexora + notificación discreta (canal silencioso, sin aviso emergente duplicado);
  - sin permiso → aviso emergente del sistema (`NotificationCompat.CallStyle`, «Contestar» abre la pantalla y contesta).
- **Ventana flotante (`:feature:incall`, `CallOverlayController`)**: `ComposeView` en `TYPE_APPLICATION_OVERLAY`, tamaño ajustado al contenido, `FLAG_NOT_FOCUSABLE | FLAG_NOT_TOUCH_MODAL` (los toques de fuera van a la app de debajo). Cápsula (foto, nombre/número, rechazar, contestar) que al tocarla se abre en tarjeta (respuestas por SMS, pantalla completa, recoger). Tras contestar se queda como control de llamada (cronómetro, silencio, altavoz, colgar). Se cierra sola al terminar o al abrir la pantalla completa. `:core:calls` no conoce `:feature:incall`: la app registra la ventana en `CallUi.overlay`.
- **Minimizar** en la pantalla de llamada (y salir con Inicio en los modos flotantes) deja la llamada en la cápsula.
- **`CallRinger`**: reproduce el tono (contacto con tono propio → tono de Nexora → predeterminado de Android → alarma como último recurso) en bucle con `USAGE_NOTIFICATION_RINGTONE`, y vibra. Respeta modo silencio/vibración, «No molestar» (`EXTRA_SILENT_RINGING_REQUESTED`; en Android 13+ `NotificationManager.matchesCallFilter`), y `onSilenceRinger` (botón de volumen). Con otra llamada activa suena el aviso de llamada en espera.
- **Tonos (`core:data/Tones`)**: lista de tonos del sistema con `RingtoneManager` (sin permisos), tonos propios copiados a `files/tonos/` (máx. 15 MB, solo audio) y escucha previa (`TonePreview`). El tono de mensaje se aplica creando un canal de notificación por tono (el sonido de un canal no se puede cambiar) y dando a SystemUI permiso de lectura solo de ese archivo mediante `FileProvider` antes de cada aviso.
- **Subir el volumen si está bajo (29-nov, petición del titular, revisado tras probarlo en su Samsung):**
  - Solo para llamadas, nunca para mensajes.
  - Mientras suena una llamada, si el teléfono está en vibración o en silencio, lo pasa a «sonido» (`AudioManager.ringerMode`) y sube `STREAM_RING` al mínimo elegido (10–100 %).
  - Todo vuelve a como estaba **al terminar la llamada**, no al contestar.
  - Desde silencio Android exige el acceso a «No molestar» (`ACCESS_NOTIFICATION_POLICY`, opcional); desde vibración no hace falta.
  - Con «No molestar» activo no se cambia nada.
  - No se usa `TelephonyCallback`: con Nexora como app de teléfono, `InCallService` ya da el estado exacto de cada llamada (sonando, activa, terminada).
- **Vigilancia de la presentación (29-nov, el titular vio que a veces solo salía la notificación):**
  - Si a los 1,5 s una llamada que suena no se ve, ni en pantalla completa ni en la ventana flotante, el servicio reintenta el estilo elegido.
  - Además cambia la notificación al aviso emergente del sistema con pantalla completa; repite el control a los 4 y a los 6,5 s.
  - Si el fabricante bloquea abrir la actividad, siempre queda el aviso con Contestar/Rechazar.
- **Cápsula durante la llamada:** cuando la pantalla de llamada deja de verse (Inicio, minimizar, otra app) con una llamada en curso, el servicio muestra la cápsula, sea cual sea el estilo de llamada entrante. Se puede desactivar.
- **Sin avisos dobles:**
  - Con la pantalla apagada se abre solo la pantalla de Nexora; la notificación queda discreta.
  - En cuanto se ve la pantalla o la ventana flotante de Nexora, el aviso emergente del sistema se retira. Así no salen la pantalla y la notificación a la vez.
- **Llamadas perdidas:**
  - Receptor de `ACTION_SHOW_MISSED_CALLS_NOTIFICATION`, protegido con `MODIFY_PHONE_STATE`, que solo tiene el sistema. Con él, Telecom deja de pedir el aviso a la app de teléfono del sistema y se lo pide a Nexora.
  - El aviso tiene «Devolver llamada» y «Mensaje».
  - Al abrir Teléfono en Nexora se marcan como vistas (`cancelMissedCallsNotification`).
  - **A verificar en Samsung:** One UI puede seguir mostrando su propio aviso.
- **Registro de la última llamada:** modo, volumen y presentación, sin datos personales, en Ajustes de llamadas, para diagnosticar en el teléfono real.
  - Android no deja a las apps cambiar la fuerza de vibración del sistema. La «Vibración intensa» usa amplitud máxima y pulsos más largos.
- **Tonos desde vídeos:** de un vídeo se extrae solo la pista de sonido sin volver a codificarla (`MediaExtractor` + `MediaMuxer`): AAC → .m4a, Opus → .ogg, Vorbis → .webm.
- **Cronómetro (29-nov):**
  - Samsung deja `connectTimeMillis` en 0. `CallManager` guarda el momento en que la llamada pasa a activa y lo usa como reserva.
  - Además, en la altura de pantalla del Samsung el cronómetro quedaba con altura 0: la columna de identidad no tenía sitio. Ahora la foto se adapta al espacio libre.
  - Lo comprueba `LlamadaTest.cronometroVisibleEnPantallaDeSamsung`.
- **Otros ajustes reales:** vibrar al sonar, sensor de proximidad, animaciones de la llamada, respuestas rápidas editables, acceso a notificaciones de Android, estado de app predeterminada y del permiso de ventana flotante, y «Mis números» (SIM 1/SIM 2).

## Consecuencias
- Permiso nuevo: `SYSTEM_ALERT_WINDOW` (especial, opcional). Sin Internet.
- Si el tono propio falla (archivo dañado), suena el de Android; si el sistema no tiene tono, el de alarma.
- La pantalla de llamada se rediseñó: identidad centrada en el espacio libre, controles en una cuadrícula de 3×2 a todo el ancho dentro de un panel translúcido (más separación), botón «Mensaje» durante la llamada y «Minimizar».
- Pruebas: `LlamadaEntranteTest` (llamadas entrantes reales del emulador en los tres modos, con otra app delante), `AjustesLlamadasTest` (selección y persistencia, tonos, Mis números), `LlamadaTest`.
- **Accesibilidad:** en el emulador, el servicio de accesibilidad de las pruebas (UiAutomator) no lista la ventana flotante. Hay que comprobar con TalkBack en un teléfono. Si no se puede usar, quien use TalkBack debe elegir «Pantalla completa», que sí es accesible.
- **Pendiente en teléfono real:** comportamiento con One UI (Samsung puede limitar ventanas flotantes en su modo de juego o en pantallas plegables), tono con Bluetooth, «No molestar» con excepciones.
