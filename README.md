# NEXORA — Contactos, Teléfono y Mensajes

> Nombre técnico interno: **Vínculo** (`app.vinculo.contactos`). Ver `docs/adr/ADR-0010-marca-nexora.md`.

Contactos, teléfono y mensajes SMS/MMS en una sola app Android, nativa, moderna y privada. Escrita desde cero en Kotlin con Jetpack Compose y Material Design 3.

- Sin permiso de Internet: tus contactos nunca salen del teléfono.
- Tema claro/oscuro/AMOLED, cuatro paletas propias (Nocturno —la de la marca NEXORA—, Turquesa, Índigo, Coral) y colores dinámicos en Android 12+.
- Licencia **MIT** (ver `LICENSE`, `THIRD_PARTY_LICENSES.md` y `AUTORIA.md`).

## Estado
**Compila sin errores** en GitHub Actions (rama `main`): APK sin permiso `INTERNET`, 122 pruebas JVM y 22 pruebas instrumentadas/UI en emulador (incluidas llamadas entrantes y salientes reales). **Falta probarlo en un teléfono real** con SIM y operador. Ver `docs/pruebas/01-matriz-de-pruebas.md` y `docs/04-hoja-de-ruta.md`.

## Qué hace
**Teléfono** · marcador con búsqueda T9, cursor y pegar número; registro de llamadas agrupado; **app de teléfono predeterminada opcional** con pantalla de llamada propia (contestar, rechazar con mensaje, silencio, altavoz/Bluetooth, espera, cambiar/unir, teclado, SIM, mensaje durante la llamada, minimizar). **Visualización de llamadas entrantes** en tres modos: pantalla completa, ventana emergente pequeña o mini ventana (cápsula) sobre otras apps (ADR-0015). Tono de llamada propio (de Android o desde un archivo, con escucha previa), vibración, sensor de proximidad, respuestas rápidas editables y **Mis números** (SIM 1 y SIM 2, con detección por el código del operador y confirmación). **Códigos del operador**: botón «Códigos» en el marcador con un panel por SIM (Tigo y Claro Honduras verificados, servicios GSM estándar y códigos propios), detección automática del operador y del cambio de SIM, motor MMI/USSD con APIs oficiales y diagnóstico, y edición completa en Ajustes (ADR-0018). Envío corregido según el comportamiento real de Android: los menús USSD como Tigo Money (`*555#`, en favoritos) van por el sistema, y solo los de respuesta única por la API, sin envíos duplicados (ADR-0019).
**Contactos** · lista con índice alfabético, búsqueda, favoritos, ficha con acciones rápidas y apps de mensajería (WhatsApp, Telegram…), editor propio (varios teléfonos, correos, direcciones, webs, fechas, foto) con **selector de país** (Honduras +504 por defecto, todos los países de libphonenumber, búsqueda por nombre/prefijo/ISO), formato automático según el país, validación real, guardado en E.164 y aviso de número duplicado (ADR-0017), grupos, importar/exportar vCard (formato propio), compartir contacto, detección y unión de duplicados, atiende los *intents* del sistema (ver, crear, editar, añadir a contacto, elegir contacto).
**Mensajes** · app de SMS/MMS predeterminada: SMS y MMS reales con la SIM elegida, estados de envío y entrega, grupos MMS, fotos/vídeo/audio/archivos con visor y reproductor, borradores, programados, archivar, fijar, proteger con huella, bloquear remitentes (lista del sistema), respuestas rápidas, respuesta desde la notificación, búsqueda, copia de seguridad cifrada opcional. **Códigos de verificación**: detecta OTP/PIN en los SMS (y, si se concede el acceso a notificaciones, en otras apps) y ofrece «Copiar código» en la notificación (ADR-0016). Tono de mensaje propio. Menú ⋮ con «Marcar todos como leídos» (requiere ser la app de SMS predeterminada).
**Ajustes** · compartidos: tema claro/oscuro/AMOLED (negro puro activado de serie), cuatro paletas, colores dinámicos, licencias.

## Compilar
Requisitos: Android Studio reciente (compatible con AGP 9.5) y JDK 17 o superior.

1. Abrir la carpeta del proyecto en Android Studio y esperar la sincronización de Gradle.
2. Ejecutar la configuración `app` en un emulador o teléfono (Android 8.0 o superior).

Por línea de comandos:
```bash
./gradlew :app:assembleDebug      # APK en app/build/outputs/apk/debug/
./gradlew :core:model:test        # pruebas unitarias
herramientas/pruebas-jvm/ejecutar.sh  # pruebas puras sin Android SDK (no compila la app)
```

## Estructura
```
app/                 Actividad, navegación, permisos, contenedor de dependencias
core/model/          Modelos, búsqueda, duplicados, T9, cifrado (Kotlin puro, con pruebas)
core/data/           ContactsContract, fotos, ajustes (DataStore)
core/designsystem/   Tema, paletas (Nocturno por defecto) y componentes
feature/contacts/    Lista, búsqueda, favoritos
feature/detail/      Ficha del contacto y acciones rápidas
core/vcard/          Lector/escritor vCard propio (Kotlin puro, con pruebas)
core/mmspdu/         Formato binario de MMS propio (Kotlin puro, con pruebas)
core/messaging/      SMS/MMS: proveedor del sistema, envío, recepción, descarga, SIM, bloqueo, notificaciones, programados, copia, Room
feature/messaging/   Conversaciones, chat, nuevo mensaje, visor multimedia, ajustes de mensajes
feature/editor/      Crear y editar contactos
feature/groups/      Grupos
feature/phone/       Marcador y registro de llamadas
feature/settings/    Ajustes generales, importar/exportar, duplicados
docs/                Análisis, especificación, arquitectura, ADR y hoja de ruta
```
