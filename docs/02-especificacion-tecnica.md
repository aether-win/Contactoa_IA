# Etapa 2 — Especificación técnica

> Documento de la etapa 2, actualizado el 2026-11-28 en lo que cambió.

## 1. Plataforma
| Elemento | Valor |
|---|---|
| Lenguaje | Kotlin 2.3 |
| Interfaz | Jetpack Compose (BOM), Material Design 3 |
| Compilación | Gradle 9.8 + Android Gradle Plugin 9.5 (Kotlin integrado en AGP) |
| SDK | `minSdk 26`, `targetSdk 36`, `compileSdk 36` |
| Java | 17 |
| Concurrencia | Corrutinas y `Flow` |
| Preferencias | Jetpack DataStore (Preferences) |
| Inyección de dependencias | Manual, con un contenedor de aplicación (ADR‑0003) |
| Navegación | Navigation Compose con rutas de texto |

## 2. Modelo de datos (módulo `:core:model`, Kotlin puro)
```
ContactSummary(id, lookupKey, displayName, photoThumbUri, isFavorite, primaryPhone)
ContactDetail(id, lookupKey, name: PersonName, photoUri, isFavorite,
              organization, phones, emails, addresses, events, websites, note, groups)
PersonName(prefix, given, middle, family, suffix, nickname, display)
LabeledValue(value, label: FieldLabel)      // teléfonos, correos, webs
FieldLabel = Mobile | Home | Work | Other | Custom(text) ...
```
Los modelos no dependen de Android: se pueden probar con JUnit en la JVM.

## 3. Origen de datos
- **Proveedor del sistema** (`ContactsContract`): fuente principal. Se lee con `ContentResolver` en `Dispatchers.IO`.
  - Lista: `Contacts.CONTENT_URI` (proyección mínima: id, lookup, nombre, miniatura, favorito, tiene teléfono) + consulta a `Phone.CONTENT_URI` para el número principal.
  - Búsqueda: filtrado en memoria sobre la lista cargada (nombre normalizado sin tildes + dígitos del teléfono). Con miles de contactos sigue siendo instantáneo; si hiciera falta se cambiará a `Contacts.CONTENT_FILTER_URI`.
  - Detalle: una consulta a `Data.CONTENT_URI` filtrada por `CONTACT_ID`, agrupando por `MIMETYPE`.
  - Cambios en vivo: `ContentObserver` sobre `Contacts.CONTENT_URI` convertido en `Flow` (`callbackFlow`).
- **Escritura** (etapa 5): `ContentProviderOperation` en lote (`applyBatch`) para crear/editar de forma atómica.
- **Preferencias**: DataStore (`tema`, `color semilla`, `colores dinámicos`, `orden`, `pestaña inicial`).

## 4. Seguridad y privacidad
- Sin permiso de Internet en el manifiesto: los datos nunca salen del dispositivo salvo que el usuario exporte o comparta.
- Permisos solicitados en el momento de uso y con pantalla explicativa.
- Llamadas mediante `ACTION_DIAL` (el usuario confirma en su marcador).
- `android:allowBackup="false"` y `dataExtractionRules` que excluyen todos los datos propios de la copia en la nube y de la transferencia entre dispositivos (ADR-0011). Copia manual cifrada de SMS/MMS con adjuntos (ADR-0012).
- Exportación por Storage Access Framework: la app no necesita acceso general al almacenamiento.
- R8/minificación activada en *release*.

## 5. Rendimiento
- Lista con `LazyColumn` y claves estables (`id`), cabeceras de letra *sticky*.
- Fotos: miniaturas cargadas bajo demanda con `ContentResolver.openInputStream` y caché LRU en memoria propia (sin biblioteca externa).
- Normalización de texto para búsqueda precalculada al cargar.

## 6. Pruebas
- Unitarias (JVM) para modelos, búsqueda, duplicados, T9, vCard, PDU MMS, cifrado y contenedor de copias: `herramientas/pruebas-jvm/ejecutar.sh` o `./gradlew test`.
- Instrumentadas y de interfaz en `app/src/androidTest` (contactos reales en el proveedor, DataStore, pantallas Compose): workflow «Compilar Vínculo» con la opción `emulador`.
- Detalle y resultados: `docs/pruebas/01-matriz-de-pruebas.md`.

## 7. Internacionalización
- Idioma base del proyecto: **español** (`values/strings.xml`). Inglés como traducción (`values-en`) en etapa posterior.
- Formato de números con `PhoneNumberUtils` del sistema (sin libphonenumber, para no añadir dependencias).
