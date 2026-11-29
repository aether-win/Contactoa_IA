# ADR-0002 — Licencia MIT

**Estado:** aceptada · **Fecha:** 2026-11-28

## Opciones
- **MIT**: texto corto, máxima libertad, compatible con uso comercial.
- **Apache 2.0**: añade concesión explícita de patentes y obligación de archivo NOTICE.

## Decisión
MIT. Todas las dependencias de ejecución son Apache 2.0, compatibles con distribuir el conjunto bajo MIT siempre que se conserven sus avisos (ver `THIRD_PARTY_LICENSES.md`).

## Consecuencias
Si en el futuro interesa la protección de patentes, se puede cambiar a Apache 2.0 sin conflicto con las dependencias actuales (el titular del copyright es único).
