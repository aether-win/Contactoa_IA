# ADR-0012: copia de mensajes v2 con adjuntos MMS

**Estado:** aceptada · **Fecha:** 2026-11-28

## Contexto
La copia cifrada de mensajes (v1) guardaba solo el texto de los SMS. Los MMS, con sus fotos, vídeos y archivos, se perdían al cambiar de teléfono o al restaurar. ADR-0011 excluye además los datos propios de la app de la copia del sistema, así que la copia manual es la única vía de conservar los MMS.

## Decisión
- **Formato v2:** `BackupCrypto` (AES‑256‑GCM, PBKDF2; cabecera `VINCULO1` sin cambios) cifra un `BackupArchive`:
  `"NXBK" | versión 1 | JSON | adjuntos binarios`. El JSON (`"version": 2`) contiene `sms` (igual que en v1) y `mms`. Cada MMS lleva fechas, bandeja, leído, SIM, asunto, direcciones con su tipo, direcciones de la conversación y partes (texto en línea o índice de adjunto).
- **Compatibilidad:** al restaurar, si el contenido descifrado no empieza por `NXBK` se trata como copia v1 (solo SMS). Las copias hechas con Vínculo se siguen pudiendo restaurar.
- **Memoria:** la copia se construye en memoria antes de cifrarla. Los adjuntos se incluyen hasta **64 MB** en total. Los que no caben se omiten (el texto del MMS sí se guarda) y la app informa de cuántos fueron.
- **Duplicados al restaurar:** un SMS ya existe si coinciden dirección, fecha y texto. Un MMS ya existe si coinciden fecha (en segundos) y bandeja.
- `BackupArchive` está en `core:model` (Kotlin puro), con pruebas JVM: ida y vuelta, truncado en cada byte, recuentos y longitudes imposibles, versión desconocida, bytes sobrantes, combinación con el cifrado.

## Consecuencias
- Las copias v2 no se pueden abrir con versiones anteriores de la app (Vínculo 0.3).
- El límite de 64 MB es conservador. Una versión futura podría escribir la copia por partes (en *streaming*) para quitarlo.
- **Pendiente de verificar en dispositivo** (requiere ser la app de SMS predeterminada): exportar y restaurar MMS reales, ver que la conversación de grupo se reconstruye con sus participantes y que las imágenes restauradas se muestran.
