# Vínculo — Contactos

Aplicación de contactos y mensajes SMS para Android, nativa, moderna y privada. Escrita desde cero en Kotlin con Jetpack Compose y Material Design 3.

- Sin permiso de Internet: tus contactos nunca salen del teléfono.
- Tema claro/oscuro, tres paletas propias (Turquesa, Índigo, Coral) y colores dinámicos en Android 12+.
- Licencia **MIT** (ver `LICENSE`, `THIRD_PARTY_LICENSES.md` y `AUTORIA.md`).

## Estado (0.1.0 — etapa 4)
Funciona: lista de contactos con cabeceras por letra e índice alfabético, búsqueda en vivo (sin tildes, por número), pestaña de favoritos en cuadrícula, detalle con teléfonos, correos, direcciones, webs, fechas, apodo y notas, acciones rápidas (llamar, SMS, correo, mapa, web, copiar), marcar favorito y eliminar con confirmación.
Provisional: el botón **Nuevo** abre el editor del sistema hasta la etapa 5. Ver `docs/04-hoja-de-ruta.md`.

## Mensajes (fase 1)
Vínculo puede ser la app de SMS predeterminada: enviar y recibir SMS reales con la SIM elegida, estados de envío y entrega, conversaciones con fotos de la agenda, búsqueda de conversaciones y de mensajes, borradores, archivar, fijar, eliminar, bloquear remitentes (lista del sistema) y responder desde la notificación. Del perfil de un contacto se abre su conversación y desde el chat se abre su perfil (o se añade el número a la agenda). **Los MMS llegan en la fase 2.**

## Compilar
Requisitos: Android Studio reciente (compatible con AGP 9.5) y JDK 17 o superior.

1. Abrir la carpeta del proyecto en Android Studio y esperar la sincronización de Gradle.
2. Ejecutar la configuración `app` en un emulador o teléfono (Android 8.0 o superior).

Por línea de comandos:
```bash
./gradlew :app:assembleDebug      # APK en app/build/outputs/apk/debug/
./gradlew :core:model:test        # pruebas unitarias
```

## Estructura
```
app/                 Actividad, navegación, permisos, contenedor de dependencias
core/model/          Modelos y búsqueda (Kotlin puro, con pruebas)
core/data/           ContactsContract, fotos, ajustes (DataStore)
core/designsystem/   Tema, paletas y componentes de Vínculo
feature/contacts/    Lista, búsqueda, favoritos
feature/detail/      Ficha del contacto y acciones rápidas
core/vcard/          Lector/escritor vCard propio (Kotlin puro, con pruebas)
core/messaging/      SMS: proveedor del sistema, envío, recepción, SIM, bloqueo, notificaciones, Room
feature/messaging/   Conversaciones, chat y nuevo mensaje
docs/                Análisis, especificación, arquitectura, ADR y hoja de ruta
```
