# ADR-0018: Códigos del operador (MMI/USSD), detección de operador y número

**Estado:** aceptada · **Fecha:** 2026-11-29 · **Encargo:** «PROMPT DE ACTUALIZACIÓN — NEXORA».

## Contexto
El encargo pide:
- un botón «Códigos» en el marcador que abra un panel flotante con los códigos del operador de cada SIM;
- bibliotecas de Honduras (Tigo, Claro) solo con códigos verificados;
- un motor compatible con MMI/USSD que use APIs oficiales, funcione con dos SIM, ofrezca el marcador del sistema como alternativa y dé un diagnóstico;
- detección del número propio (MSISDN) por capas, con confirmación del usuario;
- edición completa de los códigos en Ajustes.

Hay dos reglas expresas:
- no afirmar que un código se ejecutó si Android no lo confirma;
- no simular respuestas del operador.

## Decisión

### Modelo (`core:model`, puro Kotlin, probado en JVM)
- `ServiceCode`: id, biblioteca, categoría, nombre, descripción, código, icono, color, favorito, oculto, integrado y fuente.
- `OperatorRegistry` identifica el operador:
  - primero por MCC/MNC;
  - si no, por nombre del operador y país.

  Operadores registrados:

  | Operador | MCC-MNC |
  |---|---|
  | Tigo HN | 708-02 |
  | Claro HN | 708-01 |
  | Hondutel | 708-30 (sin biblioteca) |
  | Digicel | 708-40 (sin biblioteca) |

  Bibliotecas: `tigo_hn`, `claro_hn`, `gsm` (estándar 3GPP) y `propios`.
- `BuiltInCodes` contiene **solo códigos verificados**:

  | Biblioteca | Códigos |
  |---|---|
  | Tigo | `*594#` y `#594#` (mi número), `#123#` (saldo), `*611` (atención) |
  | Claro | `*129#` (mi número), `*120#` (saldo) |
  | GSM (3GPP TS 22.030) | `*#21#`, `*#67#`, `*#61#`, `*#62#`, `##002#`, `*#43#`, `*#31#` |

  Cada código guarda su fuente. Se descartaron por fuentes contradictorias o no hondureñas:
  - Tigo `#125#`, `#127#` y `*555#`;
  - la atención al cliente de Claro (`*11` frente a `*55`).
- `ServiceCodeFormat`: formato de texto versionado (separador U+001F) que guarda códigos propios, cambios a los integrados y los integrados borrados. `merge` añade los integrados nuevos de futuras versiones sin pisar los cambios del usuario.
- `MmiClassifier` distingue USSD, servicio suplementario, número corto, código secreto (`*#*#…#*#*`), información del dispositivo (`*#06#`), número normal e inválido. También valida `#` final y un máximo de 182 caracteres.
- `UssdText.phoneNumber` busca en la respuesta un número válido según libphonenumber, no cualquier serie de dígitos.

### Datos (`core:data`)
- `SimCards.observe` emite las SIM con `OnSubscriptionsChangedListener`, así detecta el cambio de SIM en vivo.
- `SimLine` incluye MCC/MNC, país, operador y si la SIM está lista.
- Detección del número por capas:
  1. `SubscriptionManager.getPhoneNumber` (API 33+);
  2. `SubscriptionInfo.number`;
  3. `TelephonyManager.line1Number`.
- `ServiceCodeStore`: archivo propio `codigos_servicio.txt` en almacenamiento privado, con escrituras atómicas, mutex y `StateFlow`. Los cambios se ven al instante en el panel.
- El operador elegido a mano por SIM se guarda en `SettingsRepository` (`operador_sim_N`). Puede ser automático, un operador concreto o «ninguno».

### Motor (`core:calls/CodeRunner`)

| Tipo de código | API | Qué recibe Nexora |
|---|---|---|
| USSD | `TelephonyManager.createForSubscriptionId(...).sendUssdRequest` | El texto de la respuesta, o el error de Android (`USSD_RETURN_FAILURE`, `USSD_ERROR_SERVICE_UNAVAIL`) |
| Suplementario o número corto | `TelecomManager.placeCall` con la `PhoneAccountHandle` de la SIM | Nada: el resultado lo muestra el sistema |
| Código secreto | `TelephonyManager.sendDialerSpecialCode` (requiere ser la app de teléfono) | Nada |
| IMEI y otros restringidos | Se abre `ACTION_DIAL` de otro marcador con el código escrito | Nada |

Reglas comunes:
- Una respuesta USSD sin texto tras 35 s se marca como «no confirmado».
- Los suplementarios, números cortos y códigos secretos se muestran como «entregado al sistema», nunca como «hecho».
- Cada error tiene un diagnóstico propio: sin permiso, sin SIM, SIM no lista, rechazado, servicio no disponible, sin confirmación, restringido, no es app de teléfono o fallo.
- Cuando hay alternativa, se ofrece abrir el marcador del sistema.

### Interfaz
- **Marcador:**
  - El botón «Códigos» abre un panel que crece desde el botón, con fichas de SIM, «Favoritos» y categorías.
  - Las filas aparecen escalonadas.
  - El panel se cierra al tocar fuera, al elegir un código o al pulsar una tecla.
  - Elegir un código **solo lo escribe** en el marcador; se ejecuta al pulsar llamar.
  - Con dos SIM se usa la SIM del panel o se pregunta cuál.
  - La respuesta aparece en una hoja inferior. Si trae un número, se ofrece guardarlo como número de la SIM, previa confirmación.
- **Ajustes → Teléfono → Códigos del operador:**
  - operador por SIM (automático, manual o ninguno);
  - pestañas por biblioteca;
  - añadir y editar en una hoja con validación en vivo del tipo de código, categoría, icono, color y favorito;
  - favorito, ocultar, subir y bajar, eliminar;
  - restaurar los predeterminados de la biblioteca.
- **Mis números:** botón «Detectar con `*594#`», que usa el código de la biblioteca de la SIM.
  - Muestra la respuesta real del operador.
  - Guarda el número solo si el usuario confirma.
  - Si Android no entrega la respuesta (se muestra en un diálogo del sistema), se explica y se ofrece escribir el número.
- **Mensajes:** el engranaje pasa a un menú ⋮ con «Marcar todos como leídos» y «Ajustes».
  - Marcar como leído requiere ser la app de SMS predeterminada (Android no deja escribir en el proveedor a otras apps). Si Nexora no lo es, no se toca nada y se ofrece elegirla.
  - El resultado se comprueba releyendo los no leídos y se informa cuántas conversaciones cambiaron.

## Limitaciones conocidas
- Android no permite continuar sesiones USSD con menú (responder «1», «2»…) desde `sendUssdRequest`. Nexora muestra el primer mensaje y ofrece reenviar el código por el diálogo del sistema.
- El resultado de los códigos que se entregan a Telecom (desvíos, llamada en espera, `*611`) lo muestra el sistema y no llega a Nexora.
- `*#06#` (IMEI): desde Android 10 solo las apps del sistema pueden leerlo, por eso se deriva al marcador del sistema.
- Algunos operadores o fabricantes bloquean `sendUssdRequest` para ciertos códigos. En ese caso el motor devuelve el error de Android y propone el marcador del sistema.
- Los códigos pueden cambiar sin aviso del operador: cada código integrado muestra su fuente y se puede editar u ocultar.
- No se añadió ningún permiso. Se usan `CALL_PHONE` y `READ_PHONE_STATE`, que ya existían. **No se usa INTERNET**: la verificación de códigos se hizo al desarrollar, no en la app.

## Alternativas descartadas
- **Servicio de accesibilidad para leer los diálogos USSD:** el encargo prohíbe abusar de la accesibilidad.
- **`ACTION_CALL` con `tel:` codificado:** no permite elegir la SIM de forma fiable y no devuelve respuesta.
- **Room para los códigos:** un archivo de texto basta, se prueba en JVM y no añade esquema ni migraciones.
