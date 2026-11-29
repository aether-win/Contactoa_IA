# LÉEME PRIMERO — NEXORA (antes Vínculo)

App Android propia de Daniel: **Contactos + Teléfono + Mensajes SMS/MMS** en un solo APK. El producto se llama **NEXORA**; los identificadores técnicos siguen siendo de Vínculo (`app.vinculo.contactos`) para no romper instalaciones ni datos (ADR-0010). Kotlin, Jetpack Compose, Material 3. Licencia MIT. Sin acceso a Internet.

**Repositorio:** https://github.com/aether-win/Contactoa_IA

## Estado
**Compila sin errores** (28-nov-2026, GitHub Actions, fusionado en `main`): APK sin `INTERNET`, Lint sin errores, 109 pruebas JVM y 11 pruebas instrumentadas/UI en emulador (incluida una llamada real). Nexora puede ser la **app de teléfono** con pantalla de llamada propia (ADR-0014). Para el teléfono se usa el APK **nexora-pruebas-apk** (optimizado, se instala encima). **Falta probarlo en un teléfono real** con SIM y operador (ver la matriz de pruebas).

## Leer en este orden
| Archivo | Qué contiene |
|---|---|
| `docs/continuar/01-COMO-ESTA-CONSTRUIDO.md` | Módulos, arquitectura, flujos de SMS/MMS/contactos, permisos |
| `docs/continuar/02-COMO-CONTINUARLO.md` | Cómo compilar, qué falta y en qué orden, reglas del proyecto |
| `docs/continuar/03-LIMITACIONES-Y-SOLUCIONES.md` | Lo imposible o difícil y cómo resolverlo |
| `docs/continuar/04-CONTINUAR-EN-OTRA-CUENTA-DE-CLAUDE.md` | Cómo llegar al repositorio desde otra cuenta y mensaje para pegar |
| `docs/prompts-originales/` | Las instrucciones originales del titular |
| `docs/01…04`, `docs/mensajeria/`, `docs/adr/` (ADR-0001…0011) | Análisis, especificación, arquitectura, hoja de ruta, decisiones |
| `THIRD_PARTY_LICENSES.md`, `AUTORIA.md`, `LICENSE` | Licencias y autoría |
| `herramientas/pruebas-jvm/ejecutar.sh` | Pruebas sin SDK de Android (descubre solas las clases `*Test`) |
| `docs/pruebas/01-matriz-de-pruebas.md` | Qué está probado, con qué resultado, y qué falta en dispositivo |
| `docs/marca/` | Vista previa del icono NEXORA |

## Compilar rápido
- Android Studio: abrir esta carpeta y ejecutar `app`.
- Terminal: `./gradlew test :app:assembleDebug`
- GitHub: Actions → **Compilar Vínculo** → Run workflow (manual; rama `main`; opción `emulador` para las pruebas instrumentadas).
