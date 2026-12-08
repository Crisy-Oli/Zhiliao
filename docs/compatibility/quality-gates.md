# CrossVersion: release gates and bug-to-test ledger

**Build target:** maintain long-term compatibility with the official Zhihu Android client, without treating any one app version as the only supported version.

This is an engineering verification record, not a claim that all 31 user-visible features are already tested on hardware.

## Evidence and release status

- Source branch: `dev/cross-version-11.18`
- Two reference APKs: Zhihu 11.16.0 (41605), SHA-256 `65cd8d9092ed348aa7f2aeeca474ff5169dc2679b8a15fbaa1a66f4c9fd34cb7`; Zhihu 11.18.0 (41812), SHA-256 `5633fdacf65617575c37110bab642bc80215af731abe5cab9dc7cf12963a64fa`
- Structural APK scanner: `scripts/check_host_apk.py`
- All-31-hook source/Dex name comparator: `scripts/audit_hook_anchors.py`; presence of a type **does not** prove its hook works
- Static source invariants and 31-hook inventory: `scripts/check_source_invariants.py`
- Portable randomized JVM tests: `./gradlew testDebugUnitTest`
- Legacy 27 test methods in `HookTest.java`: **Android integration tests**; skipped in plain JVM. Never count as passed by JVM CI.
- Release APK and native/Xposed-asset checks: GitHub Actions `AndroidCI.yml`
- Real LSPosed smoke and deep feature testing: **not available in CI** until a runner/device is provisioned

## Bug-to-regression coverage

| ID | Historical bug or risk | Executable regression test / barrier | Remaining uncertainty |
| --- | --- | --- | --- |
| BOOT-01 | Zhihu 11.18 changes `mercury.web.ad` to `b1`; old 52-name scan misses index 53, all hooks fail | `CompatClassFinderTest`: boundary, injective encodings, bounded 1-probe fast path; optional dependency in `Helper` | Future obfuscation can still break one feature |
| BOOT-02 | One failed Hook initialization aborts downstream Hooks | `HookBatchTest`: 1,000 randomized failure patterns; checks ordering/exception isolation | Real Android callback behavior |
| BOOT-03 | Repeated app lifecycle callback double-registers Xposed hooks | `InitOnceGateTest`: 10,000 sequential + 24 concurrent callers across repeated trials | One gate per host process |
| BOOT-04 | Missing package/version metadata causes toast NPE on startup | Guard in `MainHook`; structural CI presence | Device-only lifecycle testing |
| BOOT-05 | Logger failure breaks neighboring Hook installation | `HookBatch.safelyReport`; structural failure isolation | Logging backend behavior on device |
| ADS-01 | Feed list may be immutable; in-place deletion crashes | `ListFiltersTest`: immutable list, subclass removal, 2,000 randomized stable-filter trials | Host field assignment must be supported |
| ADS-02 | Comment list uses the same in-place mutation hazard | Shared `ListFilters.withoutType`, tested as above | Server-delivered cards may change |
| ADS-03 | Search/Comment Jackson converter classes renamed in 11.18 | `JacksonConvertersTest`: both new class fixtures + method return signatures | Future converter internals may change |
| ADS-04 | Missing optional search field disables all search filtering | `optionalField` guard + `check_source_invariants.py` | Exact UI content |
| WEB-01 | Answer WebView has same parameters with different return types | `MethodShapesTest`: exact return+args and ambiguity rejection; used by AnswerAd | Runtime class-loader structure |
| WEB-02 | Stream `available()` + one `read` truncates JSON | `StreamTransformsTest`: 1-byte reads and overflow replay | Broken network streams |
| WEB-03 | Whole-stream text conversion can corrupt arbitrary bytes | `StreamTransformsTest`: 1,000 randomized binary arrays | Malformed JSON semantics |
| WEB-04 | Rewriting `searchWords` as a string *value* changed content | `StreamTransformsTest`: only property keys are rewritten | Escaped JSON property spellings |
| WEB-05 | Full-screen enter vs exit callback confusion | `FullScreen` void enter path + source invariant; DEX callgraph comparison | Verify enter/exit on device |
| UI-01 | Global View.setVisibility/addView Xposed callbacks cause app-wide overhead | `check_source_invariants.py` rejects global hooks; `NextAnswer` only hooks target lifecycle | UI can make button visible later |
| UI-02 | Navigation getter/method overload ambiguity | `MethodShapesTest`; NavButton fail-closed selection | Host semantic correctness |
| UI-03 | Red-dot setters can return non-void or be ambiguous | `MethodShapesTest` + RedDot exact-void selection | All badge locations |
| UI-04 | Navigation style method changed return type; null result causes host exception | Static gate requires void return and `safeLegacyNavHook` | Feature can be intentionally disabled on unsupported hosts |
| UI-05 | Optional VIP class/method missing crashes whole VIP module | Static CI nullable class guard | New premium widgets |
| PERF-01 | Startup recursive cache cleanup runs on UI thread | Static gate requires worker thread `Zhiliao-CacheCleaner` | I/O duration and battery on real device |
| PERF-02 | Injecting JS on every page despite disabled controls | Source branch WebView conditional injections | Web runtime performance |
| PERF-03 | High-cost reflection scans on disabled features | Early init gates on heavy hooks; per-Hook timings in LSPosed | Cold/warm startup measurement |

A source assertion detects accidental deletion of the workaround, but is **not an equivalent substitute for a behavioral property test**. Entries without independent runtime tests remain subject to the real-device gate.

## Provable pure-function properties

1. **ListFilters:** by induction over the input prefix, the output retains exactly the objects not assignable to the excluded class, in original order and identity; input is never mutated; applying the filter a second time yields the same list content; if there is no matching ad, the original reference is returned.
2. **CompatClassFinder:** each integer in the tested bounded domain has a unique alphabetic or numbered representation, and only candidates passing the matcher can be returned. An unrecognized name returns null rather than throwing a missing-class exception.
3. **InitOnceGate:** Java `AtomicBoolean.compareAndSet(false,true)` admits at most one caller under its linearizable atomic semantics; concurrent tests exercise the guard.
4. **StreamTransforms:** if an input exceeds the rewrite budget, the returned stream replays the entire consumed prefix plus the original unread suffix. When an input fits, only exact ASCII key tokens followed by a colon are transformed; all other bytes are preserved.
5. **HookBatch:** if a Hook fails, `run()` continues processing every later entry, including if the error logger itself throws. This contract assumes `IHook.getName()` and the JVM scheduling progress normally.

These proofs address pure units and *defined input models*. They do not prove that arbitrary future Zhihu code or Android hook side effects retain semantic equivalence.

## Performance contract

- No app-wide `View.setVisibility` or `ViewGroup.addView` Hook for NextAnswer.
- Disabled heavy features avoid unnecessary reflection on startup.
- Class discovery checks preferred names first, then a finite fallback.
- `HookBatch` logs the total registration time and three slowest Hook initializers in LSPosed.
- Do not claim `100×` app startup, frame-rate or power improvement without before/after P50/P95 measured on a **single identical** device and environment.
- For reliable comparison: 10 cold starts, 30 warm starts, per-feature init timing, frame time P50/P95, memory PSS, battery and functionality/regression logs. Report medians and uncertainty.

## Signing and upgrades

Maintained branch builds can use repository secrets `KEY_STORE` (base64 JKS), `KEY_STORE_PASSWORD`, `ALIAS`, `KEY_PASSWORD`. These must remain under the repository owner's control. If secrets are not configured, the GitHub runner uses a newly generated debug signing key; **installing an update over an earlier debug-signed APK may fail**. Never store the private signing key in this public repository.

## Release acceptance

A version may be called **CI verified** only if JVM properties, source invariants, Python tests, Gradle build, APK ZIP verification, Xposed entry and both ABI libraries pass.

A version may be called **device verified** only after a real rooted Android/LSPosed installation runs all 31 feature scenarios with the exact target APK, including disabled/enabled combinations, default network paths, back navigation and crash logs. An unsupported feature must be labeled honestly rather than counted as operational.

A version may be called **performance verified** only with recorded comparative measurements. No such end-to-end measurements have been completed in this environment.

**Code size:** The request to delete half of source code is a conditional optimization target, not a justification to remove untested functionality. Source removal should be accompanied by equivalence tests and explicit retained-feature coverage.
