# Matriz de pruebas de NEXORA

Leyenda de estado: **✅ ejecutada y superada** · **⏳ preparada, sin ejecutar** · **❌ falta escribirla**.
Tipos: **JVM** (Kotlin puro, sin Android) · **Instr.** (instrumentada en emulador/dispositivo) · **UI** (Compose UI Test) · **Manual** (persona con teléfono real).

> El titular autorizó compilar y probar el 28-nov-2026. Las compilaciones y las pruebas en emulador se ejecutan en GitHub Actions («Compilar Vínculo», rama `nexora`). Lo que requiere SIM, operador o un teléfono físico sigue en ❌.

## 1. Pruebas JVM ejecutadas

**Comando:** `herramientas/pruebas-jvm/ejecutar.sh` (no compila Android ni crea APK).
**Entorno de la última ejecución (2026-11-28):** Linux x86_64, OpenJDK 21.0.13, compilador `kotlin-compiler-embeddable-2.0.21` de Gradle 8.14.3.
**Resultado:** `Resumen: 94 correctas, 0 fallidas, 94 en total.` (las mismas pruebas pasan también con `./gradlew test` en GitHub Actions).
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

**Total: 101** (incluye 7 de `PhoneTextTest`: números copiados de WhatsApp o de un texto, formatos, comparación de números). Antes: 94 (18 anteriores + 69 de la primera sesión NEXORA + 7 de `BackupArchiveTest`).

| `core/model` `BackupArchiveTest` | 7 | Contenedor de la copia v2: ida y vuelta con adjuntos, sin adjuntos, distingue v1, truncado en cada byte, recuento/longitud imposibles, versión desconocida y bytes sobrantes, combinado con el cifrado |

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
| Compilación | `./gradlew test :app:assembleDebug :app:assembleDebugAndroidTest` sin errores; APK guardado; **sin `INTERNET`** (`aapt2 dump permissions`, comprobado en cada ejecución) | CI | GitHub Actions «Compilar Vínculo» | ✅ |
| Compilación | Lint (`lintDebug`): 0 errores. Avisos revisados: plurales corregidos, `fullBackupContent` añadido; el resto son versiones de bibliotecas y sugerencias de estilo | CI | — | ✅ |
| Rol SMS | Pedir rol, aceptar, rechazar, «no volver a preguntar», quitar el rol desde Ajustes de Android | Manual | Pixel API 34/36, Samsung One UI 6+ | ❌ |
| Permisos | Revocar SMS/Contactos/Registro de llamadas con la app abierta y en segundo plano | Manual | API 33+ | ❌ |
| SIM | Una SIM, dos SIM (elegir), sin SIM, sin `READ_PHONE_STATE` (usa la predeterminada) | Manual | Samsung doble SIM | ❌ |
| SMS | Enviar corto, largo (multiparte), con tildes/emoji (UCS‑2), fallo sin cobertura y reintento, informe de entrega activado/desactivado | Manual | Operador real (Tigo/Claro HN u otro) | ❌ |
| SMS | Recibir con la app cerrada, tras reiniciar, con el remitente bloqueado | Manual | — | ❌ |
| MMS | Recibir con datos móviles; sin datos → pendiente → «Descargar»; Wi‑Fi solo (no debe prometer descarga) | Manual | Operador real con APN MMS | ❌ |
| MMS | Enviar foto grande (compresión al límite del operador), vídeo, grupo de 3 | Manual | — | ❌ |
| MMS | Comparar el PDU enviado con el de Google Messages si un operador rechaza | Manual | — | ❌ |
| Programados | Con «Alarmas y recordatorios» permitido: sale al minuto con la pantalla apagada; sin el permiso: posible retraso; reiniciar con programados pendientes; **nunca dos veces** | Manual | Samsung/Xiaomi, API 31+ y 26 | ❌ |
| Segundo plano | «Sin restricciones de batería»: el estado cambia tras aceptar el diálogo; el acceso a ajustes de la app abre la pantalla correcta | Manual | Samsung, Pixel | ❌ |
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

## 3. Pruebas instrumentadas y de interfaz (emulador)

**Dónde:** `app/src/androidTest/kotlin/app/vinculo/`. **Cómo:** «Compilar Vínculo» con la opción `emulador` (emulador `google_apis` x86_64, API 34, en GitHub Actions). Los resultados en texto quedan en la rama `registro-emulador` (`resultados.txt`).

| Prueba | Tipo | Qué comprueba | Estado |
|---|---|---|---|
| `ContactosInstrumentadoTest.crearLeerFavoritoExportarYEliminar` | Instr. | Contacto real en `ContactsContract`: crear (cuenta local), verlo llegar por el observador, leer el borrador, marcar favorito, exportar a vCard y releerlo, eliminar | ✅ API 34 |
| `ContactosInstrumentadoTest.duplicadosSoloSeSugieren` | Instr. | «Mamá»/«Madre» con el mismo teléfono se sugieren como duplicados y siguen siendo dos contactos (nada se une ni se borra solo) | ✅ API 34 |
| `ArranqueTest.primerArranqueConPermisoYPestanas` | UI/Instr. | Arranque real: botón «Permitir acceso», diálogo del sistema (UiAutomator) y las 4 pestañas. **Detectó el cierre al pedir permisos** (Fragment 1.2.x de Biometric con Activity 1.10), corregido fijando `androidx.fragment` 1.8.6 | ✅ API 34 (`c8e02c5`) |
| `AjustesInstrumentadoTest.miNumeroYPaletaSePersisten` | Instr. | DataStore: «Mi número» (sin espacios sobrantes), paleta y aviso de notificaciones descartado | ✅ API 34 |
| `PantallasUiTest.contactosVacioMuestraMensaje` | UI | Estado vacío de la lista | ✅ API 34 |
| `PantallasUiTest.pulsacionLargaSeleccionaYTocarAlternaEnModoSeleccion` | UI | Barra de selección, tocar alterna en lugar de abrir, pulsación larga selecciona (tema oscuro AMOLED) | ✅ API 34 |
| `PantallasUiTest.avisoDeNotificacionesSoloSiSePide` | UI | Aviso de notificaciones: «Activar» y «Ahora no» | ✅ API 34 |

**Resultado (ejecución de `c8e02c5`):** 7 correctas, 0 fallidas, sin cierres en el registro de Android.

**Hallazgo de la primera ejecución:** dos contactos con **el mismo nombre** se los une el propio Android al guardarlos (agregación del proveedor). La prueba se reescribió para el caso real (otro nombre, mismo teléfono).

**No automatizable aquí:** rol SMS, envío y recepción reales, MMS con operador, SIM doble, notificaciones reales y TalkBack. Siguen en la sección 2 como pruebas manuales en teléfono.

## 4. Pruebas manuales de la versión rediseñada (teléfono real)
| Caso | Qué comprobar | Estado |
|---|---|---|
| Marcador: pegar | Copiar un número en WhatsApp → Teléfono muestra «Pegar número» → queda solo el número | ❌ |
| Marcador: número nuevo | Aparecen «Crear contacto» / «Añadir a existente» / mensaje; el teclado no se mueve | ❌ |
| Marcador: número guardado | Muestra «Guardado: nombre» y abre la ficha | ❌ |
| Contactos: seleccionar | Mantener pulsado: la lista **no salta**; vibración; tocar marca o desmarca | ❌ |
| Mensajes: seleccionar chats | Mantener pulsado → varias → eliminar en lote con confirmación | ❌ |
| Chat: seleccionar mensajes | Mantener pulsado → varios → copiar / eliminar | ❌ |
| Cabecera grande | Se pliega al desplazar y vuelve al subir, en las 3 pestañas | ❌ |

## 5. Pantalla de llamada (ADR-0014)

**Última ejecución en emulador (`560d455`):** 11 correctas, 0 fallidas, sin cierres. La prueba detectó que en pantallas bajas los botones quedaban cortados; se hizo adaptable.

| Caso | Tipo | Estado |
|---|---|---|
| Entrante: «Llamada entrante», Contestar, Rechazar, Responder con mensaje | UI (`LlamadaTest`) | ✅ API 34 (`560d455`) |
| En curso: Silencio, Teclado, Altavoz, Espera, Colgar y cronómetro | UI (`LlamadaTest`) | ✅ API 34 (`560d455`) |
| Sin llamadas: «Llamada finalizada» | UI (`LlamadaTest`) | ✅ API 34 (`560d455`) |
| Llamada real saliente en el emulador: Nexora como app de teléfono → aparece su pantalla → colgar | Instr. (`LlamadaTest`) | ✅ API 34 (`560d455`) |
| Llamada entrante con el teléfono bloqueado (pantalla completa) | Manual | ❌ |
| Bluetooth y auriculares con cable | Manual | ❌ |
| Llamada en espera, cambiar y unir (según operador) | Manual | ❌ |
| SIM doble: elegir SIM al llamar | Manual | ❌ |
| Sensor de proximidad apaga la pantalla en la oreja | Manual | ❌ |
| Volver a la app de teléfono del sistema desde Ajustes de Android | Manual | ❌ |

## 6. Visualización de llamadas, tonos, códigos y contactos internacionales (ADR-0015/16/17)

**JVM:** `OtpDetectorTest` (5 grupos, 30 mensajes: los ejemplos del encargo, formatos `483 921`/`483-921`/`G-483921`/alfanumérico, varios números en el mismo mensaje, mensajes sin código, importes/fechas/teléfonos con palabra clave) y `PhoneNumbersTest` (8: Honduras por defecto y `+504 9964-3422`, formato mientras se escribe en 6 países sin cambiar dígitos, cursor, validación real, pegado con prefijo, números guardados, igualdad de formato, más de 200 países y búsqueda). Total JVM: **122 correctas, 0 fallidas**.

**Resultado (ejecución de `c79fdf4`, run 46244841501):** 22 correctas, 0 fallidas, sin cierres; Lint 0 errores; APK sin `INTERNET`.

| Prueba (emulador API 34) | Qué comprueba |
|---|---|
| `LlamadaEntranteTest.pantallaCompletaContestarYColgar` | Llamada **entrante real** (consola del emulador) con Ajustes de Android delante: se abre la pantalla completa, contestar, colgar |
| `VentanaFlotanteTest.miniVentanaNoTapaLaAppYPermiteContestarYColgar` | Mini ventana: cápsula arriba, **sin** pantalla completa, la app de debajo sigue visible; contestar y colgar desde la cápsula |
| `VentanaFlotanteTest.ventanaEmergenteRechazar` | Ventana emergente pequeña: tarjeta con Contestar/Rechazar sin pantalla completa; rechazar; la ventana se cierra sola |
| `AjustesLlamadasTest.elegirMiniVentanaSeGuardaYSeVeSeleccionada` | Selector de 3 modos; la elección se guarda y otra pantalla la muestra elegida |
| `AjustesLlamadasTest.tonosDelSistemaSeEscuchanYSeEligen` | Lista de tonos del sistema, elegir uno (se guarda), botón Escuchar → Detener |
| `AjustesLlamadasTest.misNumerosMuestraLasSim` | «Mis números» muestra la SIM del emulador como «SIM 1» |
| `AjustesLlamadasTest.copiarCodigoLoDejaEnElPortapapeles` | «Copiar código» deja el código en el portapapeles |
| `NuevoContactoTest.hondurasPorDefectoFormatoYGuardadoE164` | +504 de serie, «99643422» se ve «9964-3422», «Móvil · Honduras», en la agenda queda `+50499643422` |
| `NuevoContactoTest.buscarPaisYConservarElNumero` | Buscar «méx» → México (+52); el número se conserva y pasa a «55 1234 5678» |
| `NuevoContactoTest.pegarConPrefijoCambiaElPais` | Pegar «+34 612 34 56 78» → España, «612 34 56 78» |
| `NuevoContactoTest.avisaSiElNumeroYaExiste` | Número ya guardado en otro contacto → aviso antes de guardar |

**Hallazgos de las pruebas (corregidos):**
- La ventana flotante se añadía con tamaño 0, porque su contenido empezaba oculto para animarse, y Android no la mostraba. Ahora entra con animación pero con su tamaño real desde el primer fotograma.
- Con dos llamadas seguidas, el cierre pendiente de la ventana de la llamada anterior cerraba la de la nueva. Ahora cada llamada tiene su número y un cierre viejo no afecta a la nueva.
- El servicio podía usar un estilo de llamada desactualizado. Ahora lee los ajustes en el momento de cada llamada.
- Si Android enlazaba el servicio de una llamada nueva antes de destruir el anterior, el viejo borraba el estado del nuevo. Ahora el servicio viejo no toca el estado.

**Cómo se prueba la ventana flotante:** en el emulador, UiAutomator no lista las ventanas que una app dibuja sobre otras. La prueba comprueba la ventana real por su estado: está abierta, mide 249×52 y es visible, no hay pantalla completa y Ajustes de Android sigue delante. Después pulsa los botones en el mismo componente que dibuja la ventana, con la llamada real del emulador. Falta comprobar en un teléfono con TalkBack que la ventana se puede leer y usar.

**Pendiente en teléfono real (Samsung):** los tres modos con One UI, tono propio con Bluetooth y «No molestar», notificación de SMS con «Copiar código» con un código real, códigos de otras apps (acceso a notificaciones y «ajustes restringidos»), «Mis números» con dos SIM.

## 7. Códigos del operador y menú de Mensajes (ADR-0018)

**JVM (`ServiceCodesTest`, 8 pruebas):**
- identificación de Tigo y Claro por MCC/MNC y por nombre;
- clasificación MMI/USSD (USSD, suplementario, número corto, secreto, IMEI, inválido, sin `#`, demasiado largo);
- formato de guardado de ida y vuelta, con integrados borrados y fusión con integrados nuevos;
- extracción del número de una respuesta USSD (solo números válidos).

**Instrumentadas (`CodigosTest`, emulador API 34):**

| Prueba | Qué comprueba |
|---|---|
| `panelInsertaElCodigoSinEjecutarlo` | El botón «Códigos» abre el panel. La lista se desplaza hasta un código GSM y vuelve. Al elegir `#123#` (saldo Tigo) el panel se cierra, el código queda escrito y no se envía nada. |
| `tocarFueraCierraElPanel` | Un toque fuera del panel (sobre el teclado) lo cierra y no escribe ninguna tecla. |
| `ajustesCrudYPersistencia` | Crear, editar, favorito, ocultar, subir, borrar un integrado, restaurar y borrar el propio. El archivo en disco refleja los cambios. |
| `motorUssdRegistraElResultadoReal` | Envía `*123#`, `*#21#` y `*#06#` con el motor real y registra lo que contestó Android (ver abajo). |
| `menuDeMensajes` | El menú ⋮ abre «Marcar todos como leídos» y «Ajustes». |
| `marcarTodosComoLeidosReal` | Sin el rol de SMS el resultado es «requiere app de SMS predeterminada» y no se toca nada. |

**Resultado real del motor en el emulador** (sin operador real):

| Código | Resultado | Lectura |
|---|---|---|
| `*123#` | `NotConfirmed` | El módem simulado no contestó en 35 s; no se dio por hecho. |
| `*#21#` | `HandedOff(Telecom)` | Entregado al sistema. |
| `*#06#` | `Restricted` | IMEI: se ofrece el marcador del sistema. |

**Hallazgos de las pruebas (corregidos):**
- En pantallas pequeñas, la zona sobre el teclado medía 0 dp y el panel no se veía. Ahora flota sobre el marcador con altura mínima.
- El área para cerrar el panel quedaba tapada por el propio panel. Ahora cubre todo el marcador detrás del panel.
- Conceder el rol de SMS desde la consola reinicia la app y corta la ejecución de las pruebas. El camino con rol se prueba solo si el dispositivo ya lo tiene, así que **no se ejecutó en CI**.

**Pendiente en teléfono real:**
- `*594#` y `#123#` con una SIM Tigo;
- `*129#` y `*120#` con una SIM Claro;
- dos SIM;
- cambio de SIM en caliente;
- «Detectar con `*594#`» en Mis números;
- «Marcar todos como leídos» siendo la app de SMS predeterminada.

## 8. Corrección MMI/USSD, Tigo Money y Mis números (ADR-0019)

**Tipos de prueba:**
- *Código (JVM)*: lógica pura, sin Android.
- *Instrumentada*: emulador API 34, interfaz real y APIs reales de Android, pero sin operador.
- *Real de telefonía*: teléfono con SIM. **No se pudo hacer**: no hay dispositivo ni SIM en el entorno.

**JVM (`CodeRoutingTest`, 6 pruebas):**
- Tigo Money es favorito, de la biblioteca Tigo, con icono de dinero, y va por el sistema;
- solo `*594#`, `#594#` y `*129#` van por la API; `#123#` y los códigos desconocidos van por el sistema;
- camino según el tipo de código;
- los guardados antiguos (12 campos) toman el modo de su versión integrada y reciben Tigo Money al fusionar;
- prioridad de lo guardado sobre lo que lee la SIM, con aviso si no coinciden;
- validación de números hondureños e internacionales.

**Instrumentadas nuevas (`CodigosTest`):**

| Prueba | Qué comprueba |
|---|---|
| `tigoMoneyEnFavoritos` | Con una SIM Tigo, Tigo Money sale en Favoritos. Al tocarlo se escribe `*555#`, el panel se cierra y no se envía nada. |
| `botonCodigosJuntoAlDeLlamar` | «Códigos» queda a la izquierda del de llamar, en la misma fila, debajo del teclado y bajo la columna del `*`. El de llamar sigue centrado bajo el 0. |
| `botonCodigosEnPantallaPequena` | Lo mismo en 320×568 dp; el panel se abre con al menos 150 dp de alto. |
| `misNumerosCambiarConDosSim` | En 320 dp de ancho, «Cambiar» está en horizontal (una línea). Edita la SIM 2 sin tocar la SIM 1, rechaza un número corto, guarda en E.164, acepta un número de España en la SIM 1 y cada SIM conserva el suyo. |
| `numerosPorSimPersisten` | El número y su origen de cada SIM se guardan por separado en disco, y borrar uno no afecta al otro. |
| `motorUssdRegistraElResultadoReal` | Envía con el motor real (resultados abajo). Repetir `*555#` al instante no se reenvía (`Busy`); `*#06#` está restringido; un código con letras no se envía. |

**Resultado del motor en el emulador** (módem simulado, sin operador):

| Código | Resultado |
|---|---|
| `*594#` por la API | `NotConfirmed`: no hubo respuesta en 35 s y no se dio por hecho |
| `*555#` por el sistema | `HandedOff(Telecom)` por la SIM 1 |
| `*555#` repetido al instante | `Busy`: no se duplicó |
| `*#21#` | `HandedOff(Telecom)` |

**Hallazgos de las pruebas (corregidos):**
- En pantallas bajas (o con la tarjeta «usar como app de teléfono» arriba), el teclado de altura fija empujaba la fila de «Códigos» y llamar fuera de la pantalla. Ahora la altura de las teclas se adapta (sin letras si son muy bajas). Si ni así cabe, el marcador se desplaza y empieza mostrando la parte de abajo.
- En esas pantallas el panel quedaba de 140 dp. Ahora puede cubrir la fila de llamar mientras está abierto (se cierra al tocar fuera o al elegir).
- El aviso USSD del sistema que abre un envío real se quedaba delante de la siguiente prueba. La prueba del motor ahora lo cierra.

**Resultado final:** 136 pruebas JVM y 34/34 instrumentadas correctas en el emulador API 34.

**No se pudo probar aquí:**
- `*594#` y `*555#` con red Tigo real;
- dos SIM físicas;
- Samsung con VoLTE;
- modo avión;
- quitar permisos en ejecución: al revocarlos Android reinicia la app y corta las pruebas.

## 9. Menús USSD por la app Teléfono del fabricante (ADR-0020)
- **JVM (`menusPorLaAppDeTelefonoDelFabricante`):** con la opción activada, `*555#` y los códigos desconocidos se entregan a la app Teléfono; `*594#` sigue mostrando la respuesta en Nexora; los servicios suplementarios no cambian.
- **Emulador:** `*555#` se entregó a la app «Phone» del emulador. Esa app no acepta `ACTION_CALL`, así que se abrió con el código escrito (`SystemAppPrefilled`) y el registro de envíos lo anotó.
- **Resultado:** 137 JVM y 34/34 instrumentadas.
- **Pendiente en el Samsung:** confirmar que con la opción activada `*555#` abre el menú sin el aviso «Problema de conexión…» y revisar el registro de envíos.
