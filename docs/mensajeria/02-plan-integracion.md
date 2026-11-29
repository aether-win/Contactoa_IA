# Mensajería — Plan de integración en Vínculo

Una sola app y un solo APK. Contactos sigue siendo el núcleo; la mensajería se añade como módulos nuevos y reutiliza tema, componentes, navegación y el proveedor de contactos.

## 1. Módulos (adaptación de `features/messaging/...` a la estructura existente)

```
core/messaging/            NUEVO · datos y sistema (Android)
  telephony/               lectura/escritura del proveedor SMS/MMS, hilos, búsqueda
  send/                    SmsSender (multiparte, SIM elegida, estados de envío/entrega)
  receive/                 receptores SMS_DELIVER, WAP_PUSH_DELIVER, estados
  sim/                     SIMs activas (SubscriptionManager)
  blocking/                BlockedNumberContract
  notifications/           canal, notificación con respuesta rápida
  scheduling/              mensajes programados (WorkManager) — fase 2
  local/                   Room: metadatos de conversación (archivada, fijada, borrador), programados
  role/                    comprobación y solicitud de ROLE_SMS
feature/messaging/         NUEVO · interfaz (Compose, MVVM)
  conversations/           lista, búsqueda, archivadas
  chat/                    burbujas, redactor, selector de SIM, estados
  newchat/                 elegir contacto o escribir número
  settings/                ajustes de mensajería — fase 3
```
`contacts/` y `attachments/`, `drafts/`, `backup/` del esquema pedido quedan cubiertos así: **contactos** = `core:data` existente (no hay agenda duplicada); **borradores** = Room en `core:messaging/local`; **adjuntos** y **copia** = fases 2 y 3.

## 2. Archivos nuevos (fase 1)
- `core/messaging/**` (≈15 archivos) y su `AndroidManifest.xml` con receptores y servicio.
- `feature/messaging/**` (≈8 archivos).
- `core/data/PhoneLookup.kt`: número → contacto, sobre `ContactsContract.PhoneLookup` (lo usan contactos y mensajería).
- `docs/mensajeria/*`, `docs/adr/ADR-0007`, `ADR-0008`.

## 3. Archivos existentes que se modifican (y por qué)
| Archivo | Cambio |
|---|---|
| `settings.gradle.kts` | incluir los dos módulos nuevos |
| `gradle/libs.versions.toml` | Room, KSP, WorkManager |
| `app/AndroidManifest.xml` | filtros `SENDTO sms/smsto/mms/mmsto` y `SEND text/plain` en `MainActivity` |
| `app/MainActivity.kt` | abrir un chat cuando llega un `SENDTO` o se toca una notificación |
| `app/navigation/VinculoNavHost.kt` | barra inferior Contactos · Mensajes; rutas de chat |
| `app/AppContainer.kt` | crear los repositorios de mensajería |
| `feature/detail` | el botón **Mensaje** abre el chat dentro de Vínculo; nuevo enlace a la conversación |
| `core/data/SettingsRepository.kt`, `core/designsystem/Theme.kt` | modo **AMOLED** (negro puro) |
| `THIRD_PARTY_LICENSES.md` | nuevas dependencias |
No se elimina ni reemplaza ninguna función existente.

## 4. Fases
| Fase | Contenido | Estado |
|---|---|---|
| 1 | Rol SMS predeterminado, permisos progresivos, enviar/recibir SMS, multiparte, SIM dual, estados enviado/entregado/fallido, lista de conversaciones con fotos de contacto, chat con burbujas, búsqueda de conversaciones y mensajes, borradores, archivar, fijar, eliminar conversaciones y mensajes, bloquear remitentes, notificaciones con respuesta rápida, perfil ↔ chat, añadir número desconocido a contactos, AMOLED | **en curso** |
| 2 | MMS: recibir (descargar y mostrar fotos, vídeo, audio, archivos), enviar con adjuntos, grupos MMS, reproductor multimedia; programados con WorkManager | ✅ código escrito y compilado (ADR‑0008: PDU propio) · falta probar con operador real |
| 3 | Bloqueo con biometría/PIN, copia de seguridad cifrada opcional, ajustes de mensajería, respuestas rápidas predefinidas | ✅ compilado; copia v2 con adjuntos MMS (ADR‑0012) |
| 4 | Módulo **Teléfono** (marcador, registro de llamadas, rol `ROLE_DIALER`) | ✅ marcador T9 y registro de llamadas, **sin** `ROLE_DIALER` (ADR‑0009) |

## 5. Compatibilidad a vigilar
- **Android 8–9**: no existe `RoleManager`; se usa `Telephony.Sms.Intents.ACTION_CHANGE_DEFAULT`.
- **Android 10+**: `RoleManager.createRequestRoleIntent(ROLE_SMS)`.
- **Samsung One UI**: suele matar apps en segundo plano; la recepción no depende de que la app esté abierta porque el sistema despierta el receptor `SMS_DELIVER`.
- **SIM dual**: `SmsManager` por `subscriptionId`; si se revoca `READ_PHONE_STATE` se usa la SIM predeterminada.
- **Sin Internet**: SMS no la necesita; MMS usa datos móviles gestionados por el sistema.
- **Permisos revocados**: cada pantalla muestra qué falta y cómo concederlo.
