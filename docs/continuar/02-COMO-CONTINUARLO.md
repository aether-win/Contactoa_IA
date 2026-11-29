# 2. Cómo continuar el proyecto

## 2.1 Estado exacto (28-nov-2026, sesión NEXORA)
- **Todo el código está escrito**; 91 archivos Kotlin de producción, 11 de pruebas y 2 del arnés JVM.
- **Marca NEXORA integrada** (textos visibles, icono adaptativo y monocromo, icono de notificación, paleta Nocturno por defecto) **sin tocar `applicationId` ni datos** (ADR-0010).
- **Probado:** 87 pruebas JVM de los módulos puros (búsqueda, duplicados, T9, vCard, PDU MMS, cifrado) → todas pasan. Detalle, entorno y casos pendientes en `docs/pruebas/01-matriz-de-pruebas.md`.
- **Corregido en esta sesión** (con pruebas que lo demuestran): lector PDU robusto ante longitudes inválidas (antes podía colgarse con un MMS malformado), vCard con BOM, búsqueda con tabuladores/espacio duro, duplicados con números de 7 dígitos, texto desfasado sobre MMS en la pantalla del rol SMS, consulta del registro de llamadas sin `LIMIT` en el orden, `dataExtractionRules` (ADR-0011).
- **Cambios en código Android aún sin compilar en esta sesión:** paleta Nocturno (`Palette`, `VinculoPalette`, `MainActivity`, `AppearanceDialog`, `SettingsScreen`), import de `T9` en `PhoneViewModel`, `CallLogRepository`, nombre de copia `nexora-sms-*.vbk`, recursos XML (validados como XML bien formado).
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
2. Al terminar, el registro completo se publica en la rama **`registro-compilacion`** (`build.log`, `permisos.txt` y `estado.txt`). Claude lo lee con:
   `gh api "repos/aether-win/Contactoa_IA/contents/build.log?ref=registro-compilacion" --jq .content | base64 -d | grep -E "^e: |What went wrong" -A3`
3. Si compila, el APK queda como artefacto **vinculo-debug-apk** en la ejecución. Si el APK declara `INTERNET`, la compilación falla a propósito.
4. Lanzar desde Claude (sobre la rama de trabajo `nexora`):
   `gh api -X POST repos/aether-win/Contactoa_IA/actions/workflows/compilar.yml/dispatches -f ref=nexora`
   Para ejecutar también las pruebas instrumentadas en un emulador (API 34): añadir `-f 'inputs[emulador]=true'`. Su registro se publica en la rama **`registro-emulador`** y el informe HTML queda como artefacto **informe-pruebas-emulador**.
5. El titular autorizó compilar el 28-nov-2026 («todos los permisos»). Antes de publicar, firmar o distribuir hace falta otra autorización expresa.

### Pruebas sin Android (sirve en cualquier entorno)
`herramientas/pruebas-jvm/ejecutar.sh` compila y ejecuta las pruebas de `core/model`, `core/vcard` y `core/mmspdu` con el compilador de Kotlin incluido en Gradle.

## 2.3 Pendientes, por prioridad
1. ~~Compilar hasta cero errores~~ (hecho el 28-nov-2026 en la rama `nexora`: APK sin `INTERNET`). Falta: ejecutar Lint (`./gradlew lint`) y fusionar `nexora` en `main` cuando el titular lo apruebe.
2. **Probar en teléfono real** (ideal: Samsung con dos SIM + un Pixel):
   - pedir rol SMS; enviar/recibir SMS; SMS largo; elegir SIM; informe de entrega;
   - recibir MMS con datos móviles y sin ellos (botón Descargar); enviar foto; grupo MMS;
   - notificación con respuesta rápida; app cerrada; tras reiniciar;
   - crear/editar contacto con foto, en Google y en el teléfono; importar/exportar .vcf; unir duplicados; grupos;
   - "Añadir a contacto" desde el marcador del sistema; "elegir contacto" desde otra app;
   - modo AMOLED, paletas (Nocturno y las demás), huella;
   - icono NEXORA en distintos *launchers* y como icono temático (Android 13+).
   La lista completa está en `docs/pruebas/01-matriz-de-pruebas.md` (sección 2).
3. **Corregir lo que falle en las pruebas reales** (lo más delicado: MMS según operador, grupos MMS, cuentas de Samsung).
4. ~~Selección múltiple en la lista de contactos~~ (hecho el 28-nov-2026).
5. ~~Copia de seguridad que incluya MMS con adjuntos~~ (hecho, ADR-0012; queda quitar el límite de 64 MB escribiendo por partes).
6. Traducción al inglés (`values-en/strings.xml` en cada módulo).
7. Pruebas instrumentadas (repositorios sobre emulador) y de interfaz (ver matriz).
7b. ~~Permisos en contexto~~ (hecho: aviso de notificaciones en Conversaciones, SIM al elegirla en el chat, número en «Mi número»).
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
- El titular pidió **no compilar sin que él lo diga**; preguntar antes de lanzar compilaciones. La orden expresa es «compila».
- **Marca:** el producto es NEXORA; no renombrar `applicationId`, paquetes, bases de datos, DataStore ni la cabecera `VINCULO1` de las copias (ADR-0010).
- Las pruebas nuevas en `core/model`, `core/vcard` o `core/mmspdu` (`src/test/.../*Test.kt`) las descubre solo el arnés JVM; solo pueden usar `assertEquals/True/False/Null/NotNull/ArrayEquals` y `fail` de JUnit 4.

## 2.5 Dónde tocar para cada cosa
| Quiero… | Archivo |
|---|---|
| Añadir una pantalla | nuevo `feature/<x>` + ruta en `app/.../navigation/VinculoNavHost.kt` |
| Cambiar colores / paletas | `core/designsystem/.../theme/Color.kt` |
| Cambiar cómo se guarda un contacto | `core/data/ContactWriter.kt` |
| Cambiar lectura de mensajes | `core/messaging/telephony/TelephonyStore.kt` |
| Cambiar envío MMS / tamaños | `core/messaging/send/MmsSender.kt` |
| Formato MMS | `core/mmspdu/PduReader.kt`, `PduWriter.kt` (+ `PduTest.kt`, `PduLimitesTest.kt`) |
| Icono y marca | `app/src/main/res/drawable/ic_launcher_*.xml`, `core/messaging/.../drawable/ic_stat_message.xml`, ADR-0010 |
| Búsqueda T9 del marcador | `core/model/T9.kt` (+ `T9Test.kt`) |
| Notificaciones | `core/messaging/notifications/MessageNotifier.kt` |
| Un nuevo ajuste | `core/data/SettingsRepository.kt` + pantalla en `feature/settings` o `feature/messaging/settings` |
| Intents de otras apps | `app/src/main/AndroidManifest.xml` + `app/.../navigation/ExternalRequest.kt` |
