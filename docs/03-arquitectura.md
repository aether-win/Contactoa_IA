# Etapa 3 — Diseño de arquitectura

## 1. Visión
Arquitectura en capas con flujo de datos unidireccional (UDF):

```
UI (Compose)  ──eventos──▶  ViewModel  ──llamadas──▶  Repositorio  ──▶  ContactsContract / DataStore
     ▲                         │
     └──────── StateFlow ◀─────┘
```

- **UI**: funciones `@Composable` sin estado; reciben un `UiState` inmutable y lambdas.
- **ViewModel**: combina flujos del repositorio con el estado de la pantalla (consulta de búsqueda, pestaña) y expone `StateFlow<UiState>`.
- **Repositorio**: única puerta a los datos; interfaz en `:core:data`, implementación Android en el mismo módulo.

## 2. Módulos

```
:app                    Actividad única, navegación, contenedor de dependencias, permisos
:core:model             Modelos y utilidades puras (Kotlin/JVM, sin Android)
:core:data              Repositorios: contactos (ContactsContract) y ajustes (DataStore)
:core:designsystem      Tema Vínculo, paleta, tipografía, componentes reutilizables
:feature:contacts       Lista, búsqueda, pestañas Contactos/Favoritos
:feature:detail         Detalle del contacto y acciones rápidas
— etapas siguientes —
:feature:editor         Crear/editar contacto
:feature:groups         Grupos
:feature:settings       Ajustes
:core:vcard             Lector/escritor vCard propio (Kotlin puro)
```

Reglas de dependencia:
- `feature:*` → `core:*` (nunca entre *features*).
- `core:model` no depende de nada.
- `app` conoce a todos y es el único que conecta navegación entre *features*.

## 3. Navegación
| Ruta | Pantalla |
|---|---|
| `contacts` | Inicio con pestañas |
| `contact/{id}` | Detalle |
| `editor?id={id}` | Crear/editar (etapa 5) |
| `groups/{id}` | Miembros de un grupo (etapa 7) |
| `settings` | Ajustes (etapa 8) |

Los *intents* externos (`VIEW`, `INSERT`, `PICK`…) entran por `MainActivity` y se traducen a rutas.

## 4. Identidad visual
- Nombre: **Vínculo**. Color semilla por defecto: **verde azulado `#00897B`** con acento coral.
- Esquemas claro y oscuro generados desde el color semilla; Material You opcional en Android 12+.
- Formas: esquinas de 16‑28 dp; avatares circulares con iniciales sobre un color derivado del nombre.
- Iconografía: Material Symbols (Apache 2.0) en estilo redondeado de forma coherente.
- Movimiento: transiciones de navegación con desvanecimiento + desplazamiento, animación de elementos de lista.

## 5. Registro de decisiones
Ver la carpeta [`adr/`](adr/).
