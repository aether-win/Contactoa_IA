# ADR-0014: Nexora como app de teléfono predeterminada (pantalla de llamada propia)

**Estado:** aceptada; sustituye en parte a ADR-0009 · **Fecha:** 2026-11-28 · **Decisión del titular:** «haz la pantalla de llamadas… agrega todos los permisos necesarios».

## Contexto
ADR-0009 dejó las llamadas en la app de teléfono del sistema. El titular pidió que Nexora pueda ser la app de teléfono predeterminada, con pantalla de llamada propia. Para eso Android exige un `InCallService` completo y atender `DIAL`/`tel:`.

Como referencia funcional se recibió `RivoPhone-main.zip`. **No contiene código** (solo imágenes, capturas para la tienda y una página web) y su licencia es **propietaria («All rights reserved»)**. Se usó únicamente su lista pública de funciones. No se copió ni se miró para imitar código, pantallas, iconos ni textos. Su grabación de llamadas, que funciona con una app compañera activada por depuración inalámbrica, **no** se implementa: es un mecanismo para eludir las restricciones de Android, prohibido por el encargo.

## Decisión
- **`:core:calls`:**
  - `NexoraInCallService` (enlazado por Android con `BIND_INCALL_SERVICE`, meta-datos `IN_CALL_SERVICE_UI=true` e `IN_CALL_SERVICE_RINGING=false`, porque el tono lo pone el sistema y respeta tono, volumen y modo silencio).
  - `CallManager`: estado de las llamadas y órdenes a la API pública de Telecom (contestar, rechazar con o sin SMS, colgar, espera, cambiar, unir, SIM, DTMF, silencio, salida de audio).
  - `CallNotifier`: notificación entrante a pantalla completa y notificación en curso con cronómetro.
  - `CallActionReceiver` y `DialerRole` (pedir el rol y llamar con `TelecomManager.placeCall`).
- **`:feature:incall`:** `InCallActivity` (sobre la pantalla de bloqueo, enciende la pantalla, sensor de proximidad) e `InCallScreen`, con diseño propio de Nexora: fondo nocturno, arcos en órbita como el icono, botones redondos y animaciones.
- **`:app`:** filtros `DIAL` (con y sin `tel:`) y `VIEW tel:` → `ExternalRequest.Dial` escribe el número en el marcador. Teléfono ofrece «Usar Nexora para las llamadas» (`RoleManager.ROLE_DIALER`; Android 8–9: `ACTION_CHANGE_DEFAULT_DIALER`).
- **Dependencias:** `:feature:incall` → `:core:calls` → `:core:data`. `:core:calls` abre la actividad por nombre de clase (`CallManager.IN_CALL_ACTIVITY`), así un módulo `core` no depende de un `feature`.
- **Permisos nuevos:** `ANSWER_PHONE_CALLS`, `USE_FULL_SCREEN_INTENT`, `VIBRATE` y `WAKE_LOCK` (explícito). Ya existían `CALL_PHONE`, `READ_PHONE_STATE` y `POST_NOTIFICATIONS`. Ninguno da Internet.

## Consecuencias
- Con Nexora como app de teléfono, **la grabación de llamadas del fabricante deja de estar disponible** (solo existe en su propia app de teléfono). Se avisa en la tarjeta antes de elegir.
- Llamadas perdidas: las notifica Android (Telecom). Nexora no publica una propia.
- **Riesgo:** si la pantalla de llamada falla, el usuario podría no poder contestar. Se puede volver a la app del sistema en Ajustes de Android → Aplicaciones predeterminadas → Teléfono.
- **Pruebas:**
  - En el emulador (`LlamadaTest`): estados de la interfaz y una llamada real saliente con la pantalla de Nexora y colgar.
  - **Pendiente en teléfono real:** entrante con pantalla bloqueada, Bluetooth, llamada en espera y conferencia según operador, SIM doble y emergencias.
