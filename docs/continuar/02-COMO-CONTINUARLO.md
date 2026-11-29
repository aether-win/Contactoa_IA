# 2. Cómo continuar el proyecto

## 2.1 Estado exacto (28-nov-2026)
- **Todo el código está escrito**; ~97 archivos Kotlin.
- **Probado:** 18 pruebas JVM de los módulos puros (búsqueda, duplicados, vCard, PDU MMS, cifrado) → todas pasan.
- **NO compilado aún el conjunto Android.** La primera compilación de la etapa 4 solo dio 1 error (ya corregido); desde entonces se añadió mucho código sin compilar. **Lo esperable es que la próxima compilación dé errores pequeños** (imports, tipos). Es lo primero que hay que hacer.
- **No probado en un teléfono real.**

## 2.2 Primer paso obligatorio: compilar y corregir

### Opción A — Android Studio (en tu PC)
1. Abre la carpeta del proyecto (la que contiene `settings.gradle.kts`).
2. Requisitos: Android Studio reciente compatible con AGP 9.5, JDK 17 o 21.
3. Espera la sincronización de Gradle. Ejecuta `app` en un teléfono o emulador.
4. Por terminal: `./gradlew test :app:assembleDebug` → APK en `app/build/outputs/apk/debug/`.

### Opción B — GitHub Actions (lo que usa Claude en la nube)
El entorno de Claude en la nube **no puede descargar el SDK de Android** (Google Maven bloqueado), por eso se compila en GitHub:
1. Repositorio: `aether-win/Contactoa_IA` → pestaña **Actions** → **Compilar Vínculo** → **Run workflow** (es manual a propósito).
2. Al terminar, el registro completo se publica en la rama **`registro-compilacion`** (archivos `build.log` y `estado.txt`). Claude lo lee con:
   `gh api "repos/aether-win/Contactoa_IA/contents/build.log?ref=registro-compilacion" --jq .content | base64 -d | grep -E "^e: |What went wrong" -A3`
3. Si compila, el APK queda como artefacto **vinculo-debug-apk** en la ejecución.
4. Lanzar desde Claude: `gh api -X POST repos/aether-win/Contactoa_IA/actions/workflows/compilar.yml/dispatches -f ref=main` (Claude pedirá permiso: dile explícitamente "compila").

### Pruebas sin Android (sirve en cualquier entorno)
`herramientas/pruebas-jvm/ejecutar.sh` compila y ejecuta las pruebas de `core/model`, `core/vcard` y `core/mmspdu` con el compilador de Kotlin incluido en Gradle.

## 2.3 Pendientes, por prioridad
1. **Compilar hasta cero errores** y obtener el APK de prueba (paso 2.2).
2. **Probar en teléfono real** (ideal: Samsung con dos SIM + un Pixel):
   - pedir rol SMS; enviar/recibir SMS; SMS largo; elegir SIM; informe de entrega;
   - recibir MMS con datos móviles y sin ellos (botón Descargar); enviar foto; grupo MMS;
   - notificación con respuesta rápida; app cerrada; tras reiniciar;
   - crear/editar contacto con foto, en Google y en el teléfono; importar/exportar .vcf; unir duplicados; grupos;
   - "Añadir a contacto" desde el marcador del sistema; "elegir contacto" desde otra app;
   - modo AMOLED, paletas, huella.
3. **Corregir lo que falle en las pruebas reales** (lo más delicado: MMS según operador, grupos MMS, cuentas de Samsung).
4. Selección múltiple en la lista de contactos (favoritos/borrar/compartir en lote).
5. Copia de seguridad que incluya MMS con adjuntos.
6. Traducción al inglés (`values-en/strings.xml` en cada módulo).
7. Pruebas instrumentadas (repositorios sobre emulador) y de interfaz.
8. Firma de *release* y publicación (ver `03-LIMITACIONES-Y-SOLUCIONES.md` sobre Google Play).
9. Opcional: ser app de teléfono predeterminada (ADR-0009).

## 2.4 Reglas del proyecto (respetarlas siempre)
- **Todo en español**: código comentado, textos de la app, documentos, commits y respuestas.
- **Sala limpia**: Fossify Contacts (GPL‑3.0) y Relay SMS (en gran parte propietario) solo como referencia funcional. **Nunca copiar código, diseño, textos ni iconos** de ellos, ni meter su código en el repositorio.
- Solo bibliotecas con licencia permisiva (Apache 2.0 / MIT / BSD) y **anotarlas en `THIRD_PARTY_LICENSES.md`** y en el texto de licencias de Ajustes (`feature/settings/.../strings.xml`, `st_licenses_text`).
- Toda decisión importante → nuevo `docs/adr/ADR-00XX-*.md`.
- Sin permiso `INTERNET` (es una promesa visible al usuario).
- Arquitectura: nuevas funciones en `feature:*` o `core:*`; `feature` no depende de otra `feature`; la navegación se conecta solo en `VinculoNavHost.kt`.
- Al añadir una dependencia: versión en `gradle/libs.versions.toml`.
- El titular pidió **no compilar sin que él lo diga**; preguntar antes de lanzar compilaciones.

## 2.5 Dónde tocar para cada cosa
| Quiero… | Archivo |
|---|---|
| Añadir una pantalla | nuevo `feature/<x>` + ruta en `app/.../navigation/VinculoNavHost.kt` |
| Cambiar colores / paletas | `core/designsystem/.../theme/Color.kt` |
| Cambiar cómo se guarda un contacto | `core/data/ContactWriter.kt` |
| Cambiar lectura de mensajes | `core/messaging/telephony/TelephonyStore.kt` |
| Cambiar envío MMS / tamaños | `core/messaging/send/MmsSender.kt` |
| Formato MMS | `core/mmspdu/PduReader.kt`, `PduWriter.kt` (+ `PduTest.kt`) |
| Notificaciones | `core/messaging/notifications/MessageNotifier.kt` |
| Un nuevo ajuste | `core/data/SettingsRepository.kt` + pantalla en `feature/settings` o `feature/messaging/settings` |
| Intents de otras apps | `app/src/main/AndroidManifest.xml` + `app/.../navigation/ExternalRequest.kt` |
