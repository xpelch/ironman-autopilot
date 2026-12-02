# Ironman Autopilot — Repository Instructions

RuneLite Plugin Hub plugin for Old School RuneScape providing two progression modes (**Full Autopilot** and **Suggestions**) over a single bundled, data-driven task graph.

## Progressive Disclosure

- Read [runelite-rules.md](runelite-rules.md) before writing or reviewing code that touches RuneLite APIs, overlays, config, HTTP/Gson, file I/O, packaging, in-game testing, or Plugin Hub submission (official RuneLite guidelines and Jagex third-party client restrictions). Skip it for pure planning, docs, or JSON route authoring.

## Commands

- Run tests: `./gradlew test`
- Build JAR: `./gradlew build`
- Launch RuneLite dev client: `./gradlew run`

## Language & Framework Overrides (Precedence over global `java.md` / `tests-java.md`)

- **Java 11 target (`options.release.set(11)`):** Enforced by RuneLite's bundled JRE and Plugin Hub build. Do not use post-Java 11 features (`record`, `sealed`, `switch` expressions, text blocks).
  - Use Lombok `@Value` / `@Builder` (or `final` classes with `final` fields) for immutable value objects and DTOs.
  - Use `enum` + explicit dispatch (or polymorphic classes) for fixed sets, failing loudly on unknown cases.
- **Dependency injection:**
  - RuneLite entrypoints (`Plugin`, `Overlay`, `PluginPanel`, `AccountStateTracker`) use RuneLite's Guice `@Inject` and `@Provides` (including `@Inject Gson` — never `new Gson()`).
  - Pure domain and engine classes (`model/`, `data/`, `engine/`) use plain constructor injection into `final` fields with zero Guice or Swing dependencies.
- **Tests:** Prefer **JUnit 5** (`junit-jupiter`) for unit tests in `testImplementation` (test dependencies are not packaged into the Plugin Hub JAR). Keep unit tests fast and independent of the RuneLite client.

## Architecture & Project Rules

- **Dependencies point inward:** `model/`, `data/`, `engine/`, and `AccountState` snapshots must not depend on Swing UI, overlays, or mutable RuneLite client calls so all progression and suggestion logic is unit-testable in isolation.
- **Swing / Client thread boundary:**
  - Read `Client` state (skills, quests, varbits, item containers, world location) **only** on the client thread (event handlers or `ClientThread.invokeLater`).
  - Mutate Swing components (`PluginPanel`, cards, lists) **only** on the Swing EDT (`SwingUtilities.invokeLater`).
  - Pass immutable snapshots across the client-thread / EDT boundary.
- **Bundled data only:** Guide routes and task definitions live as JSON under `src/main/resources/data/`. No runtime web scraping or third-party backend.
- **Bank state:** RuneLite exposes bank contents only when the bank is open. Persist a per-profile bank snapshot via `ConfigManager` on `ItemContainerChanged` (`InventoryID.BANK`) and surface when no snapshot exists yet.
