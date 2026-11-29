# Documentación de autoría

## Titular
Copyright © 2026 Daniel. Licencia MIT (ver `LICENSE`).

## Cómo se creó este código
- El código fuente fue escrito desde cero con asistencia de IA (Claude, de Anthropic), bajo la dirección del titular.
- Como **material de referencia funcional** se estudió Fossify Contacts (GPL‑3.0): su lista de pantallas, opciones, permisos e *intents*. El resultado de ese estudio está redactado con palabras propias en `docs/01-analisis-funcional.md`.
- No se copiaron, adaptaron ni tradujeron clases, métodos, *layouts*, cadenas, iconos, gráficos ni archivos de configuración de la referencia. La arquitectura (Compose, módulos, repositorio propio) es distinta a la de la referencia (vistas XML y una biblioteca común externa).
- El código de referencia no forma parte de este repositorio y no debe añadirse.

## Mensajería (referencia: Relay SMS)
- Se estudió `relay-android` solo para extraer requisitos. Su licencia es mixta (Apache 2.0 + código propietario "All rights reserved"); ver `docs/mensajeria/01-analisis-relay.md`.
- Ningún archivo de Relay se copió ni adaptó. La mensajería de Vínculo se escribió desde cero sobre las API públicas de Android (`Telephony`, `SmsManager`, `RoleManager`, `BlockedNumberContract`).

## Verificaciones hechas
- Búsqueda de los términos `fossify`, `org.fossify`, `relay` y `com.relay` en el código fuente y recursos: sin coincidencias (solo aparecen en la documentación, para describir la referencia).
- Todas las dependencias de ejecución son Apache 2.0 (ver `THIRD_PARTY_LICENSES.md`).

## Limitaciones de esta declaración
- Esta documentación describe el proceso seguido; **no es una opinión legal**. Un proceso de "sala limpia" estricto separa a quien estudia la referencia de quien escribe el código; aquí ambos papeles los cumplió la misma herramienta en sesiones guiadas por el titular.
- Antes de una distribución comercial se recomienda una revisión por un abogado especializado en propiedad intelectual y, si se desea, un análisis automático de similitud de código (por ejemplo, con herramientas de detección de clones) entre este repositorio y la referencia.

## Registro de contribuciones
| Fecha | Etapa | Descripción |
|---|---|---|
| 2026-11-28 | 1‑4 | Análisis funcional, especificación, arquitectura, ADR, configuración multimódulo, lista, búsqueda, favoritos, detalle y acciones rápidas |
| 2026-11-28 | Mensajería fase 1 | Rol SMS, envío/recepción de SMS, SIM dual, estados, conversaciones, chat, borradores, archivo, fijadas, bloqueo, notificaciones con respuesta, integración con contactos, modo AMOLED |
| 2026-11-28 | Completo | MMS con PDU propio, programados, biometría, copia cifrada, editor, grupos, vCard, duplicados, intents, selector, teléfono, ajustes unificados |
| 2026-11-28 | NEXORA | Marca NEXORA (icono y paleta Nocturno diseñados desde cero, en vectores escritos a mano, sin recursos de terceros), 69 pruebas JVM nuevas, correcciones de robustez (PDU, vCard BOM, búsqueda, duplicados), `dataExtractionRules` |
| 2026-11-28 | NEXORA (2) | Compilación completa en GitHub Actions (2 errores corregidos), permisos en contexto, «Mi número», copia v2 con adjuntos MMS, selección múltiple, explicación de vincular/SIM, accesibilidad, pruebas instrumentadas/UI en emulador, Lint y comprobación automática de que no hay `INTERNET` |
