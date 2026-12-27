# Epic Fight Moveset Lab (`movesetlab`)

Mod para **Minecraft 1.21.1 (NeoForge)** + **Epic Fight 21.x** que te permite crear, editar y probar movesets personalizados de armas **en vivo dentro del juego**, sin tener que empaquetar ni recargar datapacks constantemente.

Cuando el moveset te guste, puedes exportarlo con un clic como un **datapack listo para usar** (carpeta y archivo `.zip` para Minecraft 1.21.1).

---

## Requisitos

- Minecraft `1.21.1`
- NeoForge `21.1.219+`
- Epic Fight `21.18.0+` (`1.21.1-neoforge`)

---

## Características

- **Aplicación en vivo (sin `/reload` ni reiniciar):** inyecta la `WeaponCapability` directamente usando los mismos deserializadores oficiales de Epic Fight (`WeaponTypeReloadListener` y `ItemCapabilityReloadListener`), refrescando al instante al jugador en servidor y cliente (combo, innate skill, living motions, atributos y collider).
- **Importar arma actual:** sostén cualquier arma (vanilla, Epic Fight o de otro mod) y pulsa **Importar** para copiar su moveset actual como base.
- **Editor GUI completo (tecla `M` o comando `/mlab`):**
  - **General & Collider:** item objetivo, categoría, uso en offhand, sonidos (`hit_sound`, `swing_sound`), partícula de impacto y hitbox (`number`, `size`, `center`) con presets rápidos (Espada, Espadón, Lanza, Daga, Hacha, Puño).
  - **Combos:** editor ordenado de ataques por estilo (`Auto #1..N`, `Dash` y `Air Slash`) con buscador en tiempo real de todas las animaciones cargadas en `AnimationManager`.
  - **Skill & Posturas:** selector buscable de `Innate Skill` y tabla de `Living Motions` (`idle`, `walk`, `run`, `block`, `sneak`, `jump`, etc.) con accesos rápidos.
  - **Stats:** edición por estilo de `damage_bonus`, `speed_bonus`, `impact`, `armor_negation`, `max_strikes` y `reach`.
  - **Borradores & Exportar:** guarda y carga JSONs en `config/movesetlab/drafts/` (también puedes editarlos en un editor externo y aplicarlos en caliente) y exporta el datapack completo en `config/movesetlab/exports/`.
- **Persistencia en el mundo:** los movesets aplicados en vivo se guardan en `<mundo>/data/movesetlab_live.dat` y se re-aplican automáticamente tras un `/reload` o al volver a entrar al mundo.
- **Restauración limpia:** el botón **Restaurar arma** (o `/movesetlab reset`) devuelve el arma a su capability original.

---

## Uso rápido

### Opción A — Cambio rápido al vuelo (tecla `N` o `/mlab swap`)
1. Sostén cualquier arma en tu mano principal y pruébala.
2. Pulsa **`N`** (configurable en *Controles -> Epic Fight Moveset Lab*) o escribe **`/mlab swap`**.
3. Elige cualquier **preset de Epic Fight / addons** (`[PRESET]`) o **borrador tuyo** (`[DRAFT]`) con doble clic o `Enter`: se aplica al instante sin reiniciar ni recargar datapacks.
4. Si quieres modificarlo, pulsa **Editar moveset** en esa misma ventana.

### Opción B — Editor completo (tecla `M` o `/mlab`)
1. Sostén el arma que quieres personalizar y pulsa **`M`** (o `/mlab hand` para importar siempre el arma en mano).
2. En **General & Collider**, pulsa **Importar** si quieres partir del moveset actual del arma.
3. Ajusta **Combos**, **Skill & Posturas**, **Stats** y **Collider**.
4. Pulsa **Aplicar en vivo**, cierra (`ESC`) y prueba el arma al instante.
5. Cuando quede como quieres, pulsa **Exportar Datapack**.

### Archivos generados

- Borradores editables: `config/movesetlab/drafts/<nombre>.json`
- Datapack listo para usar:
  - Carpeta: `config/movesetlab/exports/<nombre>/`
  - ZIP: `config/movesetlab/exports/<nombre>.zip` (arrástralo directamente a `<mundo>/datapacks/`)

Dentro del datapack se generan:
- `pack.mcmeta` (`pack_format: 48` para 1.21.1)
- `data/<type_ns>/capabilities/weapons/types/<type_path>.json`
- `data/<item_ns>/capabilities/weapons/<item_path>.json`

---

## Comandos

### Cliente
- `/mlab` — Abre el editor con el último borrador de la sesión.
- `/mlab hand` — Abre el editor importando el arma en la mano principal.
- `/mlab swap` — Abre el selector rápido (Quick Swap) para el arma en mano.

### Servidor (OP nivel 2)
- `/movesetlab preset <preset_id>` — Aplica un preset de Epic Fight/addon al arma que llevas en la mano (con autocompletado).
- `/movesetlab apply <borrador> [hand]` — Aplica un borrador JSON en caliente (añade `hand` para aplicarlo al arma en mano).
- `/movesetlab reset <hand|item|all>` — Restaura el arma en mano, un item concreto o todas las armas.
- `/movesetlab list` — Lista las armas con moveset en vivo activo.
- `/movesetlab drafts` — Lista los borradores JSON en `config/movesetlab/drafts/`.
- `/movesetlab export <borrador>` — Exporta un borrador a datapack (`.zip` y carpeta).

---

## Compilar desde el código fuente

```bash
./gradlew build
```

El `.jar` compilado aparecerá en `build/libs/movesetlab-1.21.1-<version>.jar`.
