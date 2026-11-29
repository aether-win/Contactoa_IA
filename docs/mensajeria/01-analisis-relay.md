# Mensajería — Análisis de Relay SMS (referencia)

Repositorio estudiado: `relay-android` (copia entregada por el titular, noviembre de 2026). Como con Fossify, aquí solo se describe **qué hace** y **qué exige Android**; no se reproduce cómo lo implementa.

## 1. Licencias: resultado de la revisión

| Parte de Relay | Licencia real | ¿Se puede reutilizar en Vínculo? |
|---|---|---|
| 581 archivos con cabecera *"Copyright 2026 Relay Messaging. All rights reserved."* | **Propietaria** (`LICENSE-RELAY`) | **No.** Prohibido copiar, modificar o usar sin permiso escrito |
| 199 archivos con *"Relay Messaging (modifications)"* | Original Apache 2.0 (SMS Tech) + **modificaciones propietarias** | **No** (no se puede separar lo Apache de lo propietario de forma segura) |
| ~281 archivos sin cabecera | Apache 2.0 según `LICENSE-RELAY`, pero `THIRD_PARTY_NOTICES.md` declara propietarios el diseño de interfaz, UX, estilos, iconos y marca | **No** (riesgo jurídico; además son sobre todo interfaz) |
| `data/.../pdu/*.java` (15 archivos) | Apache 2.0, código de AOSP (Esmertec / Android Open Source Project), sin cambios de Relay | **Sí, legalmente**, con atribución. Ver ADR‑0008 |
| Bibliotecas (Room, Compose, WorkManager, Coil, SQLCipher BSD, BouncyCastle MIT…) | Apache 2.0 / MIT / BSD | Sí, pero solo se añadirán las que hagan falta |

**Conclusión:** Relay no es "Apache 2.0 sin más". Es un proyecto mixto con la mayor parte del código **propietario**. Por eso la mensajería de Vínculo se escribe desde cero (ADR‑0007), igual que la parte de contactos. No se copia nada de Relay: ni código, ni diseño, ni textos, ni iconos (Ionicons/Twemoji tampoco se usan).

## 2. Arquitectura observada (solo como referencia de requisitos)
Capas `ui / domain / data / system / security / core`; Hilt; Room cifrado con SQLCipher; DataStore; WorkManager para programados; receptores del sistema; navegación Compose con una sola actividad. Además trae funciones fuera del alcance pedido (cifrado de extremo a extremo, enlace con escritorio por red local, GIF por Internet, modo emergencia, detector de estafas).

## 3. Lo que Android exige a una app de SMS predeterminada
Para que el sistema ofrezca la app en el rol `ROLE_SMS` (Android 10+) o en el selector clásico (8–9), el manifiesto debe tener **los cuatro** componentes:

| Componente | Acción | Permiso que lo protege |
|---|---|---|
| Receptor de SMS | `android.provider.Telephony.SMS_DELIVER` | `BROADCAST_SMS` |
| Receptor de MMS | `android.provider.Telephony.WAP_PUSH_DELIVER`, tipo `application/vnd.wap.mms-message` | `BROADCAST_WAP_PUSH` |
| Actividad de redacción | `SENDTO` con esquemas `sms`, `smsto`, `mms`, `mmsto` | — |
| Servicio "responder con mensaje" | `android.intent.action.RESPOND_VIA_MESSAGE` | `SEND_RESPOND_VIA_MESSAGE` |

Solo la app predeterminada recibe `SMS_DELIVER`/`WAP_PUSH_DELIVER`, puede escribir en el proveedor de SMS/MMS y leer/escribir la lista de bloqueo del sistema (`BlockedNumberContract`).

## 4. Funciones observadas → requisitos para Vínculo
Lista de conversaciones con búsqueda, archivo, fijadas y no leídas · chat con burbujas, estados (enviando/enviado/entregado/fallido), copiar, borrar, reintentar · SIM dual con selección al enviar · borradores por conversación · programados · bloqueo de remitentes · respuesta rápida desde la notificación · MMS (fotos, vídeo, audio, archivos, grupos) · bloqueo con PIN/biometría · copia de seguridad cifrada opcional · temas claro/oscuro/AMOLED.

## 5. Permisos que necesitará Vínculo (progresivos)
`SEND_SMS`, `RECEIVE_SMS`, `READ_SMS`, `RECEIVE_MMS`, `RECEIVE_WAP_PUSH` (todos se conceden al aceptar ser app de SMS predeterminada), `READ_PHONE_STATE` (solo para listar SIMs), `POST_NOTIFICATIONS` (Android 13+), `USE_BIOMETRIC` (cuando llegue el bloqueo). **Sin `INTERNET`**: el MMS lo descarga y envía el propio sistema (`SmsManager`), así que la app sigue sin acceso a la red.

> Aviso Play Store: Google solo permite permisos de SMS a apps que piden ser la app de SMS predeterminada y cumplen su política; Vínculo lo cumple por diseño, pero habrá que declararlo en la ficha.
