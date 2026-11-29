# ADR-0003 — Inyección de dependencias manual

**Estado:** aceptada · **Fecha:** 2026-11-28

## Decisión
Se usa un `AppContainer` creado en `VinculoApp` que construye repositorios una sola vez y fábricas de `ViewModel` (`viewModelFactory { initializer { … } }`). No se usa Hilt/Dagger/Koin.

## Motivo
Pocas dependencias, compilación más rápida, sin procesadores de anotaciones y sin licencias adicionales. Si el proyecto crece mucho, migrar a Hilt (Apache 2.0) es directo porque las clases ya reciben dependencias por constructor.
