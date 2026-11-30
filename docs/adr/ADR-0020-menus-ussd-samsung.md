# ADR-0020: Menús USSD a través de la app de Teléfono del fabricante (Samsung)

**Estado:** aceptada · **Fecha:** 2026-11-29 · Complementa ADR-0019.

## Contexto
En un Samsung con dos SIM Tigo, enviar `*555#` desde Nexora (Telecom, `placeCall` con la cuenta de la SIM) **sí** abre el menú de Tigo Money, pero a la vez aparece el aviso del sistema «Problema de conexión o código incorrecto de MMI». Desde la app Teléfono de Samsung no aparece el aviso.

## Lo que se comprobó
- Nexora envía el código **una sola vez**: hay un único camino de envío y CodeRunner bloquea las repeticiones en 3 s.
- Como el menú aparece, el envío funciona. El aviso extra lo genera la pila de telefonía del equipo.
- La app Teléfono de Samsung es una app del sistema y puede usar vías internas que no están disponibles para otras apps. Una app normal solo dispone de:
  - Telecom `placeCall`;
  - `TelephonyManager.sendUssdRequest`, que en ese equipo también mostró el aviso;
  - `TelecomManager.handleMmi`, que solo procesa PIN/PUK.
- La causa exacta dentro de la telefonía de Samsung no se pudo ver sin el registro del sistema (logcat). Las hipótesis compatibles son:
  - un primer intento por IMS (VoLTE) que falla y después la vuelta a la red clásica, que sí funciona;
  - un segundo procesamiento del mismo código por un componente de Samsung.

  No se afirma ninguna de las dos como confirmada.

## Decisión
- Nueva ruta `UssdRoute.SystemApp`: los menús USSD y los códigos USSD desconocidos se **entregan a la app de Teléfono del fabricante**.
  - Si esa app acepta `ACTION_CALL`, lo envía ella.
  - Si no, se abre con el código ya escrito y el usuario pulsa llamar.
  - Nexora informa exactamente de cuál de los dos casos ocurrió y no afirma que el servicio se abrió.
- Ajuste «Envío de menús USSD → Usar la app Teléfono» en Códigos del operador. Por defecto está **activado en Samsung** y desactivado en el resto.
- Los códigos de respuesta única (`*594#`…) siguen por la API, con la respuesta en Nexora, y los servicios suplementarios siguen por Telecom.
- **Registro de envíos** (⋮ → Registro de envíos):
  - guarda los últimos 40 envíos, con hora, código, SIM (ranura, suscripción y MCC-MNC), camino y resultado de Android;
  - solo se guarda en el teléfono y se puede copiar para diagnosticar.

## Limitaciones
- Con la entrega al marcador, Android no deja elegir la SIM: la app Teléfono usa su SIM predeterminada o pregunta.
- Si la app Teléfono no acepta `ACTION_CALL`, hace falta una pulsación más.
