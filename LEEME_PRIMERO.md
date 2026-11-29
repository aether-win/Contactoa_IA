# LÉEME PRIMERO — Vínculo

App Android propia de Daniel: **Contactos + Teléfono + Mensajes SMS/MMS** en un solo APK. Kotlin, Jetpack Compose, Material 3. Licencia MIT. Sin acceso a Internet.

**Repositorio:** https://github.com/aether-win/Contactoa_IA

## Estado
Todo el código está escrito. **Falta compilar el conjunto y probarlo en un teléfono real.** Las 18 pruebas de los módulos de lógica pura pasan.

## Leer en este orden
| Archivo | Qué contiene |
|---|---|
| `docs/continuar/01-COMO-ESTA-CONSTRUIDO.md` | Módulos, arquitectura, flujos de SMS/MMS/contactos, permisos |
| `docs/continuar/02-COMO-CONTINUARLO.md` | Cómo compilar, qué falta y en qué orden, reglas del proyecto |
| `docs/continuar/03-LIMITACIONES-Y-SOLUCIONES.md` | Lo imposible o difícil y cómo resolverlo |
| `docs/continuar/04-CONTINUAR-EN-OTRA-CUENTA-DE-CLAUDE.md` | Cómo llegar al repositorio desde otra cuenta y mensaje para pegar |
| `docs/prompts-originales/` | Las instrucciones originales del titular |
| `docs/01…04`, `docs/mensajeria/`, `docs/adr/` | Análisis, especificación, arquitectura, hoja de ruta, decisiones |
| `THIRD_PARTY_LICENSES.md`, `AUTORIA.md`, `LICENSE` | Licencias y autoría |
| `herramientas/pruebas-jvm/ejecutar.sh` | Pruebas sin SDK de Android |

## Compilar rápido
- Android Studio: abrir esta carpeta y ejecutar `app`.
- Terminal: `./gradlew test :app:assembleDebug`
- GitHub: Actions → **Compilar Vínculo** → Run workflow (manual).
