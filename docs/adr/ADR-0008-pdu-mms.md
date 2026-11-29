# ADR-0008 — Codificación de MMS (PDU)

**Estado:** aceptada — opción 1 (implementación propia), decidido por el titular el 2026-11-28 · **Fecha:** 2026-11-28

## Contexto
Para enviar y recibir MMS, Android entrega y espera mensajes en formato binario "PDU" (WAP‑209 / OMA MMS). Hay que leer `NotificationInd`/`RetrieveConf` y escribir `SendReq`.

## Opciones
1. **Implementación propia** en Kotlin (módulo `:core:mmspdu`, Kotlin puro y con pruebas). Proyecto 100 % original. Más trabajo.
2. **Reutilizar el código de AOSP** (Apache 2.0, Esmertec AG / Android Open Source Project), el mismo que trae Relay en `data/.../pdu/` sin cambios propietarios. Legal con licencia MIT del proyecto siempre que se conserven las cabeceras y se añada un archivo `NOTICE`. No obliga a cambiar la licencia.

## Recomendación
Opción 1, para mantener la regla de "todo el código es original". La opción 2 es válida si se prefiere rapidez; en ese caso se tomaría de AOSP, no de Relay.

## Resultado
Módulo `:core:mmspdu` (Kotlin puro): `PduReader` (m-notification-ind, m-retrieve-conf, m-send-conf…) y `PduWriter` (m-send-req con SMIL generado, m-notifyresp-ind), escrito a partir de las especificaciones públicas OMA MMS ENC y WAP-230. Pruebas en `PduTest` (ida y vuelta, notificación construida a mano, respuesta). No contiene código de AOSP ni de Relay.

## Adenda 2026-11-28 — robustez ante PDU malformados
Los PDU llegan del operador o de cualquiera mediante WAP Push, así que el lector debe terminar siempre. `PduReader` comprueba cada longitud (`valueLength`, `uintvarInt`, `skip`, cabeceras y datos de cada parte) contra los bytes restantes y rechaza con `PduException` lo que no cuadra: PDU sin tipo, longitudes negativas o desbordadas y datos truncados. Así nunca retrocede ni reserva memoria según un recuento declarado. Hay pruebas con truncado byte a byte, 3 000 entradas aleatorias y 3 000 mutaciones con semilla fija, todas con límite de tiempo (`PduLimitesTest`). Un MMS truncado queda pendiente y puede volver a descargarse. Hay que comprobar con operadores reales que ningún MMSC legítimo envía partes con longitudes mayores que los datos.
