# ADR-0016: Códigos de verificación (OTP) y notificaciones compactas

**Estado:** aceptada · **Fecha:** 2026-11-29 · **Encargo:** «PROMPT MAESTRO», secciones 5 y 6.

## Contexto
Se pide detectar códigos (OTP, PIN) en mensajes de cualquier servicio y ofrecer «Copiar código» con un toque, en una notificación compacta superior como la de WhatsApp.

Hechos de Android:
- El aviso emergente superior (heads-up) lo dibuja el sistema para los canales de prioridad alta. En Samsung, con el estilo «Breve», se ve como la cápsula de las capturas. Dibujar una notificación propia encima de otras apps sería un «overlay» innecesario: se usa la notificación del sistema.
- Los SMS los recibe Nexora directamente (app de SMS predeterminada).
- Los mensajes de **otras apps** solo son legibles con `NotificationListenerService` y el «Acceso a notificaciones», que concede el usuario. Android 13+ marca ese ajuste como restringido para apps instaladas desde un archivo. Algunas versiones recientes ocultan los códigos a estos servicios: entonces no hay texto que analizar.

## Decisión
- **`core:model/OtpDetector`** (Kotlin puro, sin IA externa ni red), con varias señales:
  - palabras de verificación en varios idiomas (código, PIN, OTP, clave, verify, login, senha…);
  - cercanía del número a esas palabras y longitudes típicas;
  - formatos `483 921`, `483-921`, `G-483921` y alfanuméricos tras «código:»;
  - descarta importes, unidades, fechas, horas, decimales, teléfonos (`+`, «llama al») y tarjetas;
  - penaliza referencias (pedido, orden, factura, cuenta, #);
  - elige el candidato con más puntos si supera el umbral.

  21 casos de prueba en `OtpDetectorTest`, con varios números por mensaje y mensajes sin código.
- **SMS (`MessageNotifier`):**
  - la notificación conserva `MessagingStyle` (foto del contacto como `Person`, Responder, Marcar como leído);
  - si hay código, pone primero la acción «Copiar 483921», muestra el código en negrita y en el subtítulo;
  - no se hace en conversaciones protegidas; con la vista previa desactivada se ofrece «Copiar código» sin mostrarlo.
- **Otras apps (`OtpNotificationListener`, opcional):**
  - analiza título, texto y último mensaje;
  - si encuentra un código, publica una notificación compacta propia (canal «Códigos de verificación», prioridad alta) con nombre e icono de la app de origen y «Copiar código»;
  - se retira sola a los 10 min y no repite un código ya mostrado en los últimos 3 min;
  - para mostrar nombre e icono se declara `<queries>` de apps con icono en el lanzador;
  - se puede apagar en Ajustes de mensajes.
- **Copiar (`OtpCopyReceiver`):**
  - portapapeles con `EXTRA_IS_SENSITIVE`;
  - confirmación: en Android 13+ la del sistema; antes, un aviso;
  - en la notificación de otra app, pasa a «Código copiado».

## Consecuencias
- Sin permisos nuevos de ejecución; el servicio de notificaciones se activa solo si el usuario lo decide. Nada sale del teléfono (sin Internet).
- Limitación: el aspecto exacto de la notificación emergente lo decide el sistema/fabricante.
