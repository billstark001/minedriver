# Architecture and extension contract

## Components

| Module | Responsibility |
| --- | --- |
| `gradle-plugin` | Public DSL; native launch adapters; independent source set; fresh owned JavaExec sessions; embedded immutable agent/API extraction; native report verification. |
| `agent` | Instrumentation entry point, loopback RPC, game-thread dispatch, versioned adapters, scenarios, screenshot/fixture/performance functions and reports. |
| `hooks` | Dependency-free bootstrap-visible frame clock, bounded sample ring, input gate and transient render callback. Embedded in the agent, appended to the bootstrap search path at launch. |
| `api` | Loader-neutral `Scenario`, `ProbeContext`, `DriverExtension`, `ExtensionRegistry`, `Selector`, `DriverException`. |
| `protocol` | Connection model, JSON/atomic writes, RPC client and command schemas. |
| `cli` | Local commands/watch and MCP 2025-11-25 stdio tools bridge. |
| `test-support` | Simulated Minecraft-shaped client, used only in tests; not published, embedded in the driver or a compatibility claim. |

The agent is a standalone shaded JAR. ASM and Gson are relocated into MineDriver's internal namespace to avoid Fabric/NeoForge dependency collisions. Minecraft types are resolved using the game's loader; shared API types always come from the agent's copy to avoid scenario class-identity conflicts. Frame/input/render transformers refer to bootstrap-visible helpers backed by JDK state. Render callbacks pass native objects transiently to the agent listener, which copies bounded value snapshots and clears per-frame identities; no native object graph is exposed through the public API or retained in completed snapshots.

The standalone agent publication uses a dependency-free Maven POM and omits thin-component Gradle module metadata. The plugin/API/protocol publications retain their normal component metadata, and the Gradle plugin marker supports local Maven consumption. Dependency licenses are bundled in JAR resources; the test-support module has no publication.

The transformer matches the exact Minecraft class and supported `(boolean) -> void` frame method. It prefers `renderFrame` when both it and `runTick` exist and is idempotent. The lifecycle worker waits for a completed frame before invoking Minecraft methods, so it never initializes Minecraft's static state on an agent thread.

## Lifecycle and threading

1. Gradle prepares the native launcher/assets and compiles the independent `minedriver` source set.
2. A content-addressed embedded agent is extracted, then an unused run/report directory and run ID are created. Seed files are copied; symlinks are rejected.
3. The agent locks the session output, installs bootstrap hooks and writes a random loopback connection. `agent.status` works during startup.
4. Startup waits for the native title screen and resource overlay completion. Accessibility onboarding can continue automatically. NeoForge loading screens fail promptly with `STARTUP_WARNINGS` or `STARTUP_ERRORS`, rather than waiting for the session watchdog. `acceptedStartupWarnings` accepts exact `modId:translationKey` pairs after diagnosis; every issue must match. Accepted/rejected issues are retained in the `startup.warnings` report step. There is no broad warning override; errors and uninspectable loading screens always fail. Continue-button lookup uses NeoForge's native FML translation, including screens whose labels are literal Components.
5. Check mode executes the plan and scenarios; interactive mode serves commands until `session.close`. Commands run on workers, with game actions serialized by a fair reentrant lock. Cached status and discovery bypass action locking, and RPC dispatch uses independent workers so queued requests do not exhaust a four-worker pool.
6. Short native actions are scheduled on the Minecraft or integrated-server event loop. Workers may wait for conditions/frames; game/server threads must not block waiting for themselves.
7. Completion writes JSON/JUnit XML/HTML, then atomically writes the result marker last. Gradle validates identity, completeness, verdict and process exit.

Shutdown, uncaught main/render-thread failures and the overall watchdog write explicit failure outcomes. On ordinary completion the agent asks Minecraft to stop. If the owned client cannot exit within the shutdown deadline, it is halted with the terminal verdict’s exit code (zero for success, nonzero for failure). A nonzero exit fails Gradle even if a PASS report exists. Interactive mode defaults to no session deadline, but its individual actions remain bounded. Check mode suppresses Fabric's Swing error dialog so failed mod discovery cannot wait for an unseen confirmation indefinitely.

One monotonic operation deadline covers fair-lock admission and every nested dispatch/wait. The unified `RuntimeObserver` owns bootstrap/title/world observation; the old session-ready and world-await implementations have been removed. Status queries SDL/GLFW focus and GLFW visibility independently of Minecraft’s initial cached focus flag, and records pause, readiness, blocking screen/overlay and observation/heartbeat age, with the last failing phase preserved. Each concurrent wait owns its own registration and deadline; completing an older wait cannot overwrite a newer wait or terminal state. Heartbeat age comes directly from the completed-frame hook, independently of observer sampling. Predicate exceptions and early-expired waits retain evidence and restore their deadline scope. Failure reporting uses cached evidence so a stalled game cannot prevent the primary result from being written. Cancellation skips queued actions that have not started. It cannot safely interrupt a running game callback. The fair command lock serializes individual operations, not an entire multi-command scenario as a transaction; avoid issuing competing workflows from multiple clients. Custom Java code runs with full process privileges, and extensions must follow the threading contract.

## Input and geometry

`InputTransformer` instruments exact supported handler, poll, cursor, focus and native mouse-grab signatures. Scoped automation bypasses external-event filtering; virtual pressed keys are visible to standard native polling. Input queue generation tags invalidate pending events at isolation boundaries. The client-owned lease controller resets native input on transitions and restores its lost-focus-pause option on close. Hook completeness is observable and mandatory when isolation is requested. Expiry is enforced at input boundaries; restoration quarantine includes native key-state polling. Session cleanup releases injected keys even without isolation, and failed presses pair cleanup with the original failure. Finite and asynchronous scenarios share one busy guard; closing rejects queued actions and new scenarios while leaving cached status available. Extension-constructor failures restore options and close listeners, profiler and class loader.

`ui.snapshot` is the sole UI inspection surface. Native widget geometry and explicit Cloth adapters distinguish layout, hit and clipped bounds; unknown bounds remain null. Container slots include menu/container indices and empty stacks. `VisualTransformer` observes native text/item render-state bounds; snapshots include transforms, scissor clipping, frame/screen identity and explicit capture limits/failures. Render observations do not infer arbitrary shader output or occlusion. Screenshots write a paired UI JSON and report request/completion frame numbers.

Filesystem diagnostics are shared by the plugin and agent, with separate process-owned files. They record state before/after directory creation, seed copy and client execution. Windows token probing uses a bounded hidden PowerShell child inheriting the primary token; it does not inspect impersonation tokens. No ownership/ACL mutation is performed.

## Public Java API

`Scenario.run(ProbeContext)` runs off the game thread. Use `context.call(...)`, selector helpers and `context.require(...)` for assertions. `context.await(description, timeout, condition)` polls a bounded condition and refuses game-thread waits.

`context.onClient(Callable)` and `context.onServer(Callable)` are for **short, nonblocking** work with typed Minecraft APIs. Do not call commands, wait for render frames, perform long IO or await another game thread from inside them. Prefer returning immutable snapshots rather than retaining live objects. `onServer` requires a local integrated server; it cannot inspect a remote server's private state.

```java
public final class ModProbe implements Scenario {
    @Override public void run(ProbeContext context) {
        boolean available = context.onClient(() -> MyClientController.isReady());
        context.require(available, "Controller must be ready");
        context.screenshot("controller");
    }
}
```

Compile such code in the consuming project's source set; MineDriver does not depend on the mod's classes.

## Custom commands and stable IDs

An extension has a public no-argument constructor and implements `DriverExtension.register`. Only `custom.*` names may be registered, and duplicate names fail startup. Registration runs off the game thread. The handler receives a context and JSON parameters; schedule game access explicitly:

```java
public final class ModExtension implements DriverExtension {
    @Override public void register(ExtensionRegistry registry) {
        registry.register("custom.metrics", "Read mod task state", true,
            (context, parameters) -> context.onClient(() ->
                Map.of("queued", MyClientController.queuedCount())));
    }
}
```

Register with `mineDriver.extensionClasses.add('example.ModExtension')`. The read-only flag describes changes to game state for tools clients; keep it accurate. Custom parameter schemas are generic objects in this version, so document and validate your handler's arguments. A handler must return null, strings, booleans, finite numbers, maps with string keys or iterables of these values. Cycles, live game objects, depth >32 and >8192 values fail with `INVALID_EXTENSION_RESULT`.

`registry.identify(widget, "mod.screen.action")` gives a weakly held, language-independent ID. Register actual widget instances when creating/reinitializing the screen, on the client thread. IDs are queried as `{"stableId":"mod.screen.action"}`. The [ScreenExtension example](../examples/scenarios/ScreenExtension.java) demonstrates IDs, native buttons, semantic activation and input clicks; no production entrypoint is needed.

The unsafe `java.invoke` command is separately opt-in and restricted to explicit public static reflection; ordinary custom Java scenarios already have full code privileges. This is a debugging convenience, not a security boundary.

## Build integration boundaries

Agent configuration accepts only its declared fields and the `check`/`interactive` modes. Native framework checks use their own Gradle tasks and never enter the agent lifecycle.

The launch adapters currently cover standard JavaExec, Fabric Loom 1.17.11 and NeoForge ModDevGradle 2.0.147. Loader task internals needed for launch are explicitly isolated in `LoaderLaunchAdapters`; unavailable contracts fail rather than guessing another launcher. Native classpath argument files, asset preparation, loader environments and NeoForge deferred classpath providers are retained.

A basic JavaExec project's scenario/JAR build can reuse the configuration cache (tested). Loom driver launches explicitly declare incompatibility because native providers are evaluated during configuration; broader live-launch configuration-cache support is not promised. Profiles inherit global options and override native source task, plan and scenarios. Cross-version adaptation occurs at the game API boundary, not by rewriting the consuming mod.

`MinecraftAdapter` selects exact versions from one shared matrix. The 26.4 and 26.4.1 adapter uses the SDL key event with its repeat flag, the path-only file drop callback and the new mouse state contract. Server commands parse with `ParseBox` and execute the validated Brigadier context chain, preserving numeric results and syntax errors. The 26.2 through 26.4.1 contracts share the GUI-owned screen API, 26.1.2/1.21.11 retain Minecraft-owned screens/targets, and the 1.21.1 adapter owns primitive input callbacks, native window handles, legacy screenshots and world teardown. 1.21.11 has a separate character-event constructor. Input polling preserves a live key local across older bytecode's chopped stack-map frames. NeoForge DevLaunch argument files are expanded before the isolated game directory is substituted; original launcher files are not modified. Native loader environment variables merge after ordinary JavaExec variables, matching the source launcher's execution contract.

1.21.1 uses separate immediate-render transformers/capture with the current pose and scissor. Later versions capture native render states, including 1.21.11's earlier package path. Cloth entries without native layout bounds report null; native category-header hit rectangles remain available. Runtime adapter classes keep one agent JAR and require no consuming-project preprocessing plugin.

For Fabric 1.21.1/1.21.11, `mineDriverMappings` joins Mojang's client mappings to the consuming project's Loom `official -> named` Tiny file through obfuscated class/member names and descriptors. It reads native client class headers to resolve inherited members omitted from Tiny, without loading game classes. The pinned Loom 1.17 metadata/client-provider contract supplies the client JAR and official mapping URL/SHA-1; mapping-io parses both formats. Mojang-named projects emit an identity bridge without downloading additional mappings. Yarn projects verify/cache the official mappings and generate their bridge in `build/minedriver/mappings/`; no upstream mapping data is packaged in MineDriver JARs. Cached data supports offline preparation.

The agent installs immutable `RuntimeNames` before registering hooks. `Reflect` translates canonical Mojang classes/members to actual development names, including mod overrides of mapped game methods. For mapped names, `MappedTransformer` gives each existing transformer a temporary canonical bytecode view and translates the transformed bytes back, including descriptors and inherited member references. Identity names register the original transformers directly and retain direct class/field names and exact native callback lookup. The JVM and user scenarios keep the project's native namespace. UI types/selectors and reported game class names remain canonical; `session.inspect.mappingNamespace` reports `named` for the generated Loom bridge or `mojang` for identity names. Production/intermediary runtimes remain outside the supported matrix.

The public API/package and protocol 1 are small extension boundaries, but the project is at version 0.x and future compatibility changes will need migration notes. Further Minecraft versions require explicit mapped class/field/event/frame contracts and real integration tests.
