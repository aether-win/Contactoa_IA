# ADR-0001 — Desarrollo independiente ("sala limpia")

**Estado:** aceptada · **Fecha:** 2026-11-28

## Contexto
Se usa Fossify Contacts (GPL-3.0) como referencia para entender qué debe hacer una app de contactos. Su licencia exige que las obras derivadas se distribuyan también bajo GPL-3.0, lo que impediría una licencia permisiva.

## Decisión
- La referencia se consulta solo para extraer **requisitos funcionales** (pantallas, flujos, permisos, intents), que quedan redactados con palabras propias en `docs/01-analisis-funcional.md`.
- Todo el código, recursos, cadenas, iconos y nombres de Vínculo se escriben desde cero.
- No se copian clases, métodos, *layouts*, cadenas de texto, gráficos ni archivos de configuración.
- No se depende de `org.fossify:commons` ni de ningún otro artefacto de Fossify.
- El código de referencia nunca se incluye dentro del repositorio de Vínculo.

## Consecuencias
- Más trabajo inicial (capa de datos y vCard propias).
- Riesgo residual: la similitud funcional es inevitable (todas las apps de contactos hacen lo mismo); las funcionalidades y las APIs públicas de Android no son protegibles, la expresión concreta del código sí. Ver `AUTORIA.md` sobre la recomendación de revisión legal.
