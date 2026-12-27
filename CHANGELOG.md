# Changelog

## [Unreleased]

## [0.5.0] - 2026-12-27

- Support the stable Minecraft 26.4 and 26.4.1 development clients on Fabric and NeoForge. Keep explicit version checks for unverified patches and prereleases.
- Isolate SDL file-drop events with the new path-list callback and retain the earlier window-handle signatures.
- Adapt keyboard repeat, mouse state and the server command parser to 26.4. Resolve SDL shortcut keys with the current keyboard layout and verify Select All in a real text field.
- Exercise the new versions in the compatibility fixtures. Check screenshot dimensions and visible text and item draws against the paired UI snapshot.
- Report the installed distribution version with minedriver --version. Update the wrapper to Gradle 9.9.4 for the current Loom fixtures.

## [0.4.0] - 2026-11-13

- Add opt-in Iris activation and deliberate GLSL compile-failure scenarios with project-owned shader packs, actual pipeline/error evidence, game-frame pixel assertions and recovery checks. The separate integration fixture uses the existing scenario/extension/profile APIs without adding core rendering APIs or dependencies.
- Extend the explicit runtime matrix with Minecraft 26.1.2, 1.21.11 and 1.21.1 alongside 26.2/26.3. Add native input, character events, screenshots, screen ownership, world teardown and legacy immediate-render adapters.
- Support Yarn development mappings on Fabric 1.21.1 and 1.21.11 through a verified Mojang-to-Loom mapping bridge. Java scenarios use the project's native names, while MineDriver selectors and reports use Mojang names.
- Preserve key polling across chopped stack-map locals and handle remapped covariant methods while retaining ambiguous-overload rejection. Expand NeoForge DevLaunch program argument files before replacing the isolated game directory, and retain native loader environment variables when cloning launches.
- Add repeatable Fabric/NeoForge compatibility fixtures with native input isolation, text entry, resource reload, background movement, server assertions, inventory clicks and version-matched Cloth controls.
- Document agent skill installation with `npx skills`, GitHub CLI and Codex, and add guidance for visual, shader and cross-version regression tests.
- Record the [26.3 release recheck and 26.4 snapshot status](https://github.com/billstark001/minedriver/blob/v0.4.0/docs/validation.md#040-release-verification-2026-11-13).

## [0.3.0] - 2026-10-18

- Derive agent/MCP identity, manifests, artifact names and consumer init-script paths from the single `gradle.properties` version through generated build metadata.
- Breaking Java API: custom `Driver` implementations must provide `await(...)` and `isGameThread()`; compatibility defaults are removed. See the [upgrade notes](https://github.com/billstark001/minedriver/blob/v0.3.0/docs/releasing.md#upgrading-to-030).
- Replace the UI inspection API with a single `ui.snapshot` object: widget hit/layout/clipped bounds, Cloth expansion, container slots, native rendered text/items, frame/screen identity and paired screenshot geometry. No legacy command alias is registered.
- Add scoped standard-game input isolation, virtual key polling, expiring owned leases, queue generations, input cleanup and independent background execution. Missing required hooks fail explicitly.
- Consolidate startup/title/world waits into a lifecycle observer with cached status, actual focus/pause, heartbeat/last-failure evidence and shared operation deadlines. Remove the broad warning override; only diagnosed exact warning identities may proceed.
- Record directory owners, ACLs and process/token identity from Gradle and the client without modifying permissions.
- Preserve successful shutdown-deadline exit codes. Real focus regressions hide/restore the owned native window and assert unchanged dimensions, background input and world entry.
- Enforce lease expiry at input/acquire/renew/release boundaries, quarantine held-key polling after restoration, and release injected keys on callback failure and session close. Closed input controllers reject new automation.
- Make observer waits independent under concurrency, derive heartbeat age from completed frames, retain failures from predicates/watchdogs/shutdown, and preserve terminal evidence through cleanup.
- Share scenario ownership between finite checks and interactive starts; prevent queued actions and new scenarios after close. Restore options and close resources when extension initialization fails.
- Remove superseded state sampling, reflection setters, screenshot target fallback and obsolete FML production-field probing. Supported 26.2/26.3 input differences use explicit native adapters. Reject unknown configuration fields and the unused agent framework mode; native framework checks remain separate tasks.

## [0.2.0] - 2026-10-16

### Fixed

- World creation and connection now wait for loading-screen dismissal as well as player/level availability, preventing immediate gameplay shortcuts from being lost during world entry.
- NeoForge loading issues fail promptly with structured diagnostics. Exact `acceptedStartupWarnings` entries permit diagnosed warnings and record them in the report; errors never proceed. Continue-button activation supports NeoForge's eagerly translated literal labels.
- Fresh native client crash reports before the first completed frame terminate startup with `STARTUP_CRASH`, including loader-handled failures that never reach the uncaught-exception handler.

### Added

- Tag-driven GitHub releases package the standalone agent, API, protocol, hooks, Gradle plugin and CLI distributions with SHA-256 checksums. This does not publish the plugin to the Gradle Plugin Portal.

## 0.1.0-SNAPSHOT

- Initial Gradle-plugin/Java-agent architecture, loader-neutral scenario and extension API, local authenticated RPC, CLI and MCP tools.
- Explicit Minecraft 26.2/26.3 native UI/input/settings/resource adapters; isolated launch directories, completed-frame hooks and structured failure handling.
- World fixtures and authoritative snapshots, visual comparison, performance/JFR sampling and native-framework report orchestration.
- Real Fabric/NeoForge client integration fixtures, native Fabric GameTest and NeoForge JUnit examples, cross-platform driver CI and regression tests.
- English/Chinese usage documentation, extension contracts, compatibility evidence and bundled dependency notices.

This is an unpublished development snapshot. No release tag or automatic release workflow is created.

[Unreleased]: https://github.com/billstark001/minedriver/compare/v0.4.0...HEAD
[0.4.0]: https://github.com/billstark001/minedriver/compare/v0.3.0...v0.4.0
[0.3.0]: https://github.com/billstark001/minedriver/compare/v0.2.0...v0.3.0
[0.2.0]: https://github.com/billstark001/minedriver/releases/tag/v0.2.0
