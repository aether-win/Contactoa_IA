# Matriz de pruebas de NEXORA

Leyenda de estado: **✅ ejecutada y superada** · **⏳ preparada, sin ejecutar** · **❌ falta escribirla**.
Tipos: **JVM** (Kotlin puro, sin Android) · **Instr.** (instrumentada en emulador/dispositivo) · **UI** (Compose UI Test) · **Manual** (persona con teléfono real).

> Regla del titular: nada de compilar la app Android, instrumentar ni generar APK hasta que diga «compila». Por eso todo lo que no es JVM queda en ⏳/❌.

## 1. Pruebas JVM ejecutadas

**Comando:** `herramientas/pruebas-jvm/ejecutar.sh` (no compila Android ni crea APK).
**Entorno de la última ejecución (2026-11-28):** Linux x86_64, OpenJDK 21.0.13, compilador `kotlin-compiler-embeddable-2.0.21` de Gradle 8.14.3.
**Resultado:** `Resumen: 87 correctas, 0 fallidas, 87 en total.`
(El proyecto declara Kotlin 2.3.10 para Gradle; el arnés usa el 2.0.21 que trae Gradle 8.14.3. Las mismas pruebas deben pasar con `./gradlew test` cuando se autorice compilar.)

| Clase | Nº | Cubre |
|---|---|---|
| `core/model` `ContactSearchTest` | 5 | Consulta vacía, tildes/mayúsculas, orden de palabras, dígitos, letra de sección |
| `core/model` `ContactSearchLimitesTest` | 11 | Tabulador y espacio duro, solo espacios, lista vacía, solo símbolos, número con formato, menos de 3 dígitos, emoji/ñ, 20 000 contactos (< 2 s), consulta de 10 000 caracteres |
| `core/model` `DuplicateFinderTest` | 4 | Nombre sin tildes, prefijo distinto, unión transitiva, sin duplicados |
| `core/model` `DuplicateFinderLimitesTest` | 13 | Número local de 7 dígitos ↔ con prefijo, formatos equivalentes, **casos que NO deben unirse** (mismos 7 finales con 8+ dígitos, números cortos 911/*611#, nombres de < 3 letras, solo símbolos, nombres parecidos), correo con mayúsculas/espacios, texto sin @, registros de distintas cuentas, 20 000 contactos |
| `core/model` `BackupCryptoTest` | 2 | Ida y vuelta, contraseña incorrecta |
| `core/model` `BackupCryptoLimitesTest` | 9 | Contenido vacío, cabecera `VINCULO1` (compatibilidad), sal/nonce aleatorios, byte alterado en sal/nonce/datos/etiqueta, cabecera alterada, truncado/vacío, contraseña vacía, 4 MiB, el error no filtra datos |
| `core/model` `T9Test` | 4 | Letras → dígitos, tildes/mayúsculas/espacios, dígitos y símbolos, prefijos |
| `core/vcard` `VCardTest` | 3 | Ida y vuelta 3.0, 2.1 quoted-printable, 4.0 solo FN y grupos `item1.` |
| `core/vcard` `VCardLimitesTest` | 12 | BOM UTF‑8, plegado con espacio/tabulador, escapes 3.0, QP ISO‑8859‑1 con salto suave, campos múltiples y tipos en minúsculas/comillas/`VALUE=uri`/`X-`, entradas inválidas y binarias, tarjeta sin `END`, foto `data:` y remota ignorada, fechas, plegado sin partir emojis, 1 000 contactos ida y vuelta, escapes del escritor |
| `core/mmspdu` `PduTest` | 4 | m-send-req ida y vuelta, m-notification-ind a mano, m-notifyresp-ind, direcciones |
| `core/mmspdu` `PduLimitesTest` | 20 | Vacío, sin tipo, Content-Type antes del tipo, Value-length enorme/desbordado/mayor que lo restante, cabecera desconocida enorme, recuento de partes 2³⁵, longitudes de parte inválidas, uintvar y long-integer demasiado largos, truncado en cada byte, 3 000 entradas aleatorias y 3 000 mutaciones con semilla fija (con límite de tiempo: detecta bucles infinitos), m-retrieve-conf con asunto ISO‑8859‑1 y 3 partes (SMIL, texto Latin‑1, PNG), 5 adjuntos con nombres repetidos/acentos, informe de entrega, respuestas diferida/rechazada, charset desconocido, multipart vacío |

**Total: 87** (18 anteriores + 69 nuevas).

### Errores reales que encontraron estas pruebas (corregidos)
| Prueba | Fallo antes de corregir | Corrección |
|---|---|---|
| `PduLimitesTest` (varias) | Longitudes negativas/enormes hacían retroceder el lector (riesgo de bucle infinito en el receptor), `IllegalArgumentException` por capacidad negativa, `ArrayIndexOutOfBounds` con PDU truncado, PDU sin tipo aceptado | `PduReader`: `uintvarInt()`, `skip()` y `valueLength()` comprueban límites; partes sin reserva previa; datos truncados se rechazan con `PduException` |
| `VCardLimitesTest.archivoConBomUtf8…` | Se perdía el primer contacto de archivos con BOM | `VCardParser.unfold` quita el BOM inicial |
| `ContactSearchLimitesTest.tabuladores…` | Tabulador o espacio duro impedían encontrar contactos | Separación por cualquier espacio Unicode |
| `DuplicateFinderLimitesTest.numeroLocalDeSiete…` | "123-4567" y "+1 555 123-4567" no se detectaban | Comparación asimétrica de 7 dígitos (sin unir dos números largos distintos) |

**Limitaciones conocidas (documentadas, no fallos):** el lector PDU no cubre toda la especificación OMA (por ejemplo, parámetros de Content-Type con códigos largos se tratan como binario; m-send-conf con Response-Text se salta). Los duplicados son transitivos: dos números largos distintos que terminan igual que un mismo número de 7 dígitos quedan en el mismo grupo *sugerido*.

## 2. Pruebas Android pendientes (requieren «compila»)

| Área | Caso | Tipo | Dispositivo / API / operador | Estado |
|---|---|---|---|---|
| Compilación | `./gradlew test :app:assembleDebug` sin errores; manifiesto fusionado **sin `INTERNET`** (`aapt dump permissions` o `apkanalyzer manifest permissions`) | CI | GitHub Actions «Compilar Vínculo» | ⏳ |
| Compilación | Lint acepta `data_extraction_rules.xml` y vectores con degradado `aapt:attr` | CI | — | ⏳ |
| Rol SMS | Pedir rol, aceptar, rechazar, «no volver a preguntar», quitar el rol desde Ajustes de Android | Manual | Pixel API 34/36, Samsung One UI 6+ | ❌ |
| Permisos | Revocar SMS/Contactos/Registro de llamadas con la app abierta y en segundo plano | Manual | API 33+ | ❌ |
| SIM | Una SIM, dos SIM (elegir), sin SIM, sin `READ_PHONE_STATE` (usa la predeterminada) | Manual | Samsung doble SIM | ❌ |
| SMS | Enviar corto, largo (multiparte), con tildes/emoji (UCS‑2), fallo sin cobertura y reintento, informe de entrega activado/desactivado | Manual | Operador real (Tigo/Claro HN u otro) | ❌ |
| SMS | Recibir con la app cerrada, tras reiniciar, con el remitente bloqueado | Manual | — | ❌ |
| MMS | Recibir con datos móviles; sin datos → pendiente → «Descargar»; Wi‑Fi solo (no debe prometer descarga) | Manual | Operador real con APN MMS | ❌ |
| MMS | Enviar foto grande (compresión al límite del operador), vídeo, grupo de 3 | Manual | — | ❌ |
| MMS | Comparar el PDU enviado con el de Google Messages si un operador rechaza | Manual | — | ❌ |
| Programados | Programar, cerrar la app, ahorro de batería: tolerancia de minutos (no exacto) | Manual | Samsung/Xiaomi | ❌ |
| Notificaciones | Respuesta rápida, marcar leído, sin vista previa, pantalla de bloqueo | Manual | API 33+ (permiso de notificaciones) | ❌ |
| Copia de SMS | Exportar/restaurar con contraseña correcta/incorrecta; copia antigua `vinculo-sms-*.vbk` abre en NEXORA | Instr./Manual | — | ❌ |
| Contactos | Leer/escribir en cuenta Google, teléfono y **SIM de solo lectura** (no ofrecerla como destino) | Instr. | Emulador + dispositivo | ❌ |
| Contactos | Lote de cambios (`applyBatch`), foto desde cámara/galería, observador de cambios externos | Instr. | Emulador | ❌ |
| Contactos | *Intents*: VIEW, INSERT, EDIT, INSERT_OR_EDIT, PICK (contacto/teléfono/correo), vCard VIEW/SEND, «Añadir a contacto» desde el marcador del sistema | Manual | — | ❌ |
| Duplicados | Revisar y unir con `AggregationExceptions`; verificar que nada se une ni borra sin confirmar | Instr./Manual | — | ❌ |
| Importar vCard | Archivo con BOM exportado de Outlook/Windows; confirmación antes de guardar | Manual | — | ❌ |
| Teléfono | T9, número desconocido, historial con y sin permiso, llamada directa vs. `ACTION_DIAL`, consulta del registro sin `LIMIT` | Manual | API 30+ | ❌ |
| UI | Navegación de las 4 pestañas, estados vacío/error/carga | UI | Emulador | ❌ |
| Apariencia | Nocturno/Turquesa/Índigo/Coral × claro/oscuro/AMOLED × color dinámico; quien ya tenía paleta la conserva tras actualizar | Manual | API 31+ y 26 | ❌ |
| Icono | Adaptativo en *launchers* Pixel/Samsung, máscara circular y *squircle*, icono temático monocromo (API 33+), icono de notificación en la barra | Manual | API 26, 33, 36 | ❌ |
| Accesibilidad | TalkBack en las 4 pestañas, texto al 200 %, contraste | Manual | — | ❌ |
| Privacidad | Transferencia a otro teléfono (Android 12+): los datos de Room/DataStore no se copian | Manual | 2 dispositivos | ❌ |
| Logs | `adb logcat` durante envío/recepción: ningún contenido de mensaje ni número completo | Manual | — | ❌ |

**Nota:** una prueba con un *mock* del operador **no** valida un envío real; esas filas solo se marcan ✅ con un teléfono y una SIM reales.
