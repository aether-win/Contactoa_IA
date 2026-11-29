# 1. Cómo está construido NEXORA (código: Vínculo)

Contactos + Teléfono + Mensajes SMS/MMS en **una sola app Android** (un solo APK).
Kotlin 2.3 · Jetpack Compose · Material 3 · Gradle 9.8 + AGP 9.5 (Kotlin integrado en AGP) · minSdk 26 (Android 8) · targetSdk 36.
Licencia propia **MIT**. Sin permiso de Internet.

## 1.1 Mapa de módulos

```
app/                    Actividad única, navegación, permisos, contenedor de dependencias, selector para otras apps
core/model/             Kotlin puro: modelos, búsqueda, duplicados, T9, cifrado de copias    (con pruebas)
core/vcard/             Kotlin puro: lector/escritor vCard 2.1/3.0/4.0 propio                (con pruebas)
core/mmspdu/            Kotlin puro: formato binario de MMS (PDU) propio                     (con pruebas)
core/data/              Contactos (ContactsContract), grupos, fotos, ajustes (DataStore),
                        identificación de números (PhoneLookup), proveedor de archivos
core/designsystem/      Tema (4 paletas: Nocturno por defecto, Turquesa, Índigo, Coral;
                        claro/oscuro/AMOLED, dinámico), componentes
core/messaging/         SMS/MMS: proveedor del sistema, envío, recepción, descarga MMS, SIM,
                        bloqueo, notificaciones, programados (WorkManager), copia, Room
feature/contacts/       Lista, búsqueda, índice alfabético, favoritos, selector de contactos
feature/detail/         Ficha del contacto, acciones rápidas, compartir vCard, apps (WhatsApp…)
feature/editor/         Crear/editar contacto (todos los campos, foto, cuenta)
feature/groups/         Grupos y miembros
feature/messaging/      Conversaciones, chat, nuevo mensaje, visor multimedia, ajustes de
                        mensajes, bloqueo biométrico
feature/phone/          Marcador con T9 (lógica T9 en core/model) y registro de llamadas
feature/settings/       Ajustes generales, importar/exportar vCard, duplicados
```

Reglas de dependencia: `feature:*` → `core:*`, nunca entre *features*; solo `:app` conoce a todos y conecta la navegación (`app/.../navigation/VinculoNavHost.kt`).

## 1.2 Arquitectura (MVVM + flujo unidireccional)

```
Pantalla Compose (sin estado) ──eventos──▶ ViewModel ──▶ Repositorio ──▶ API de Android
            ▲                                 │
            └────────── StateFlow ◀───────────┘
```

- **Inyección manual** (ADR-0003): `app/AppContainer.kt` crea repositorios una vez; las fábricas de ViewModel están en `VinculoNavHost.kt`.
- **Mensajería** usa además un *singleton* `core/messaging/Messaging.kt` (`Messaging.get(context)`) porque los receptores del sistema no tienen acceso al contenedor de `:app`.
- **Datos vivos**: cada repositorio expone `Flow` alimentado por `ContentObserver`, así la interfaz se actualiza sola cuando otra app cambia contactos o mensajes.

## 1.3 Fuentes de datos

| Dato | Dónde vive | Clase |
|---|---|---|
| Contactos | `ContactsContract` del sistema (no hay copia propia) | `core/data/AndroidContactsRepository.kt`, `ContactWriter.kt` |
| Grupos | `ContactsContract.Groups` | `core/data/GroupsRepository.kt` |
| Nombre/foto de un número | `ContactsContract.PhoneLookup` con caché | `core/data/PhoneLookup.kt` |
| SMS/MMS | Proveedor `Telephony` del sistema | `core/messaging/telephony/TelephonyStore.kt`, `MmsStore.kt` |
| Archivadas, fijadas, protegidas, borradores, MMS pendientes, programados, respuestas rápidas | Room `mensajeria.db` | `core/messaging/local/MessagingDatabase.kt` |
| Ajustes (tema, paleta, AMOLED, informes, vista previa, bloqueo, llamada directa) | DataStore `ajustes` | `core/data/SettingsRepository.kt` |
| Llamadas recientes | `CallLog` del sistema | `feature/phone/CallLogRepository.kt` |

## 1.4 Flujos clave

**Recibir SMS:** sistema → `SmsDeliverReceiver` (`SMS_DELIVER`, solo la app predeterminada) → `Messaging.receiveSms` → comprueba bloqueo → inserta en proveedor → desarchiva → `MessageNotifier`.

**Enviar SMS:** `ChatViewModel.send` → `MessagingRepository.send` (1 a 1 sin adjuntos = SMS) → `SmsSender` (divide en partes, SIM elegida, fila "enviando") → `SmsStatusReceiver` marca enviado/fallido/entregado.

**Recibir MMS:** `MmsWapPushReceiver` (`WAP_PUSH_DELIVER`) → `PduReader` lee m-notification-ind → guarda `PendingMms` → `MmsDownloader` llama `SmsManager.downloadMultimediaMessage` (archivo en `VinculoFileProvider`) → `MmsDownloadReceiver` → `PduReader` lee m-retrieve-conf → `MmsStore.persistIncoming` → confirma al operador con `PduWriter.notifyResponse` → notificación. Si falla (sin datos), queda pendiente y la lista muestra "Descargar".

**Enviar MMS** (adjuntos o grupo): `MmsSender` comprime fotos al límite del operador → `PduWriter.sendRequest` (multipart/related + SMIL) → `MmsStore.insertOutgoing` → `SmsManager.sendMultimediaMessage` → `MmsSentReceiver`.

**Rol SMS:** `core/messaging/role/SmsRole.kt` (RoleManager en Android 10+, `ACTION_CHANGE_DEFAULT` en 8–9). Componentes obligatorios en `core/messaging/src/main/AndroidManifest.xml` + filtros `SENDTO sms/smsto/mms/mmsto` en `app/src/main/AndroidManifest.xml`.

**Contactos – guardar:** `EditorViewModel.save` → `ContactWriter.operations` (lote `ContentProviderOperation`: actualiza filas existentes por id, inserta nuevas, borra las quitadas) → `applyBatch`.

**Intents que atiende** (`app/.../navigation/ExternalRequest.kt`): ver contacto, QUICK_CONTACT, INSERT, EDIT, INSERT_OR_EDIT, vCard (VIEW/SEND), `sms:`/`smsto:`, compartir texto; `PickContactActivity` atiende PICK (contacto, teléfono, correo).

## 1.5 Navegación (`VinculoNavHost.kt`)
Barra inferior: **Teléfono · Contactos · Mensajes · Ajustes**. Rutas en español (`contacto/{id}`, `editor?id=…`, `chat/{hilo}?texto=…`, `multimedia?uri=…`, etc.). Mensajes va envuelto en `MessagingGate` (pide el rol SMS y, opcionalmente, huella) y cada chat protegido en `ChatEntry`.

## 1.6 Seguridad y privacidad
Sin `INTERNET` · datos propios excluidos de la copia y la transferencia del sistema (ADR-0011) · notificaciones ocultas en pantalla de bloqueo y opción sin vista previa · conversaciones protegidas con `BiometricPrompt` (vuelve a bloquear tras 1 min fuera) · copia de SMS cifrada AES‑256‑GCM + PBKDF2 (`core/model/BackupCrypto.kt`) · archivos temporales en caché privada compartidos solo con permiso puntual · ningún contenido de mensajes en logs.

## 1.7 Permisos
Contactos: `READ_CONTACTS`, `WRITE_CONTACTS` (al modificar). Mensajes: `SEND_SMS`, `RECEIVE_SMS`, `READ_SMS`, `RECEIVE_MMS`, `RECEIVE_WAP_PUSH` (llegan con el rol), `READ_PHONE_STATE`/`READ_PHONE_NUMBERS` (SIM, opcionales), `POST_NOTIFICATIONS`. Teléfono: `READ_CALL_LOG`, `CALL_PHONE` (opcional). Biometría: la añade la biblioteca.

## 1.8 Documentos relacionados
`docs/01…04` (análisis, especificación, arquitectura, hoja de ruta) · `docs/mensajeria/` (análisis de Relay y plan) · `docs/adr/ADR-0001…0009` (decisiones) · `THIRD_PARTY_LICENSES.md` · `AUTORIA.md`.
