# 4. Continuar en otra cuenta de Claude

## 4.1 Dónde está el proyecto
- **Repositorio de GitHub:** https://github.com/aether-win/Contactoa_IA (cuenta `aether-win`, rama `main`).
- **Rama de registros de compilación:** `registro-compilacion` (se crea al compilar con GitHub Actions).
- **Copia completa:** el ZIP `Vinculo-proyecto-completo.zip` (incluye el historial de git en `.git`).

> El repositorio es **público** (está marcado como plantilla pública). Si quieres que sea privado: GitHub → Contactoa_IA → *Settings* → *Danger Zone* → *Change visibility*.

## 4.2 Cómo hacer que la otra cuenta de Claude llegue al repositorio
1. En la otra cuenta, abre **claude.ai → Configuración → Conectores** (o "Connectors") y conecta **GitHub** iniciando sesión con la cuenta de GitHub **aether-win** (o una cuenta con acceso de escritura a ese repositorio).
2. Abre una conversación nueva (la de código/Claude Code o la app de escritorio) y escribe:
   > Agrega el repositorio **aether-win/Contactoa_IA** con permiso de escritura y clónalo.
3. Claude lo añadirá a la sesión y lo clonará. Si dice que no tiene acceso, revisa que GitHub esté conectado con esa cuenta y que el repositorio esté autorizado para la app de Claude en GitHub (*GitHub → Settings → Applications → Claude → Repository access*).
4. **Alternativa sin GitHub:** sube el ZIP a la conversación y pide: "Descomprime este proyecto y continúa".

## 4.3 Mensaje para pegar en la nueva conversación
Copia esto tal cual:

```
Continúa el proyecto Vínculo (app Android de Contactos + Teléfono + Mensajes SMS/MMS).
Repositorio: aether-win/Contactoa_IA (rama main). Agrégalo con permiso de escritura y clónalo.

Antes de hacer nada, lee en este orden:
1. LEEME_PRIMERO.md
2. docs/continuar/01-COMO-ESTA-CONSTRUIDO.md
3. docs/continuar/02-COMO-CONTINUARLO.md
4. docs/continuar/03-LIMITACIONES-Y-SOLUCIONES.md
5. docs/prompts-originales/ (mis instrucciones originales)

Reglas:
- Todo en español, siempre (respuestas, código comentado, textos, commits).
- Sala limpia: NO copies nada de Fossify ni de Relay; solo código propio.
- Licencia MIT; solo dependencias Apache 2.0/MIT/BSD y anótalas en THIRD_PARTY_LICENSES.md.
- No compiles hasta que yo te diga "compila". Cuando lo diga, usa GitHub Actions
  (workflow "Compilar Vínculo", manual) y lee los errores en la rama registro-compilacion.

Primera tarea: [escribe aquí lo que quieras, por ejemplo "compila y corrige todos los errores hasta sacar el APK"].
```

## 4.4 Qué debe saber la nueva cuenta (resumen)
- En la nube de Claude **no se puede compilar Android**: se compila en GitHub Actions (ver `02-COMO-CONTINUARLO.md`, sección 2.2).
- Las pruebas JVM sí se pueden correr allí: `herramientas/pruebas-jvm/ejecutar.sh`.
- Para lanzar la compilación Claude usa `gh api -X POST repos/aether-win/Contactoa_IA/actions/workflows/compilar.yml/dispatches -f ref=main`; el sistema le pedirá tu confirmación.
- Los ZIP de referencia (Fossify Contacts y Relay SMS) **no están incluidos** a propósito (separación legal). Si hacen falta para comparar funciones, súbelos de nuevo a la conversación; nunca deben añadirse al repositorio.
