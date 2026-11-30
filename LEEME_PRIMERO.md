# LÉEME PRIMERO — NEXORA (antes Vínculo)

App Android propia de Daniel: **Contactos + Teléfono + Mensajes SMS/MMS** en un solo APK. El producto se llama **NEXORA**; los identificadores técnicos siguen siendo de Vínculo (`app.vinculo.contactos`) para no romper instalaciones ni datos (ADR-0010). Kotlin, Jetpack Compose, Material 3. Licencia MIT. Sin acceso a Internet.

**Repositorio:** https://github.com/aether-win/Contactoa_IA

## Estado
**29-nov-2026, noche (rama `codigos2`, fusionada en `main`):**
- **Corrección MMI/USSD** (ADR-0019). Causa del fallo intermitente: Android informa los menús USSD como fallo y deja la sesión abierta, lo que bloquea los códigos siguientes. Ahora los menús van por el sistema.
- **Tigo Money** (`*555#`) en favoritos.
- **Marcador:** botón «Códigos» junto al de llamar y panel rediseñado.
- **Mis números:** «Cambiar» arreglado, con edición validada por SIM y origen del número.
- **Pruebas:** 136 JVM y 34/34 instrumentadas. Las pruebas con red real quedan pendientes.

**29-nov-2026 (rama `codigos`, fusionada en `main`):**
- **Códigos del operador** (ADR-0018):
  - botón «Códigos» en el marcador, con un panel por SIM;
  - Tigo y Claro Honduras verificados, más los servicios GSM;
  - motor MMI/USSD con diagnóstico;
  - Ajustes → Códigos del operador (añadir, editar, ordenar, ocultar, restaurar);
  - «Detectar con *594#» en Mis números.
- **Mensajes:** menú ⋮ con «Marcar todos como leídos».
- **Pruebas:** 130 JVM y 29 instrumentadas en el emulador.

**29-nov-2026 (rama `nexora-v2`, fusionada en `main`):**
- Compila sin errores en GitHub Actions y el APK no tiene `INTERNET`.
- Pruebas: 122 JVM y 22 instrumentadas/UI en el emulador.
- Funciones nuevas:
  - tres modos de **visualización de llamadas entrantes** (pantalla completa, ventana emergente pequeña, mini ventana), probados con llamadas entrantes reales del emulador (ADR-0015);
  - **tono de llamada y de mensaje** del sistema o desde un archivo, con escucha previa;
  - **códigos de verificación** con «Copiar código» (ADR-0016);
  - **nuevo contacto internacional**: Honduras +504 por defecto, formato, validación y E.164 (ADR-0017);
  - **Mis números** (SIM 1/SIM 2);
  - AMOLED de serie sin destello al abrir;
  - pantalla de llamada rediseñada.

Antes (28-nov): Nexora como **app de teléfono** (ADR-0014). Para el teléfono se usa el APK **nexora-pruebas-apk**, que va optimizado y se instala encima. **Falta probarlo en un teléfono real** (ver la matriz de pruebas, secciones 2, 5 y 6).

## Leer en este orden
| Archivo | Qué contiene |
|---|---|
| `docs/continuar/01-COMO-ESTA-CONSTRUIDO.md` | Módulos, arquitectura, flujos de SMS/MMS/contactos, permisos |
| `docs/continuar/02-COMO-CONTINUARLO.md` | Cómo compilar, qué falta y en qué orden, reglas del proyecto |
| `docs/continuar/03-LIMITACIONES-Y-SOLUCIONES.md` | Lo imposible o difícil y cómo resolverlo |
| `docs/continuar/04-CONTINUAR-EN-OTRA-CUENTA-DE-CLAUDE.md` | Cómo llegar al repositorio desde otra cuenta y mensaje para pegar |
| `docs/prompts-originales/` | Las instrucciones originales del titular |
| `docs/01…04`, `docs/mensajeria/`, `docs/adr/` (ADR-0001…0019) | Análisis, especificación, arquitectura, hoja de ruta, decisiones |
| `THIRD_PARTY_LICENSES.md`, `AUTORIA.md`, `LICENSE` | Licencias y autoría |
| `herramientas/pruebas-jvm/ejecutar.sh` | Pruebas sin SDK de Android (descubre solas las clases `*Test`) |
| `docs/pruebas/01-matriz-de-pruebas.md` | Qué está probado, con qué resultado, y qué falta en dispositivo |
| `docs/marca/` | Vista previa del icono NEXORA |

## Compilar rápido
- Android Studio: abrir esta carpeta y ejecutar `app`.
- Terminal: `./gradlew test :app:assembleDebug`
- GitHub: Actions → **Compilar Vínculo** → Run workflow (manual; rama `main`; opción `emulador` para las pruebas instrumentadas).
