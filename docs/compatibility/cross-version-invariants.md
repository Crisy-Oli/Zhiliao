# Cross-version compatibility: invariants, proofs, and counterexamples

## Scope / verified inputs

- Host APK 11.16.0 (41605): SHA-256 `65cd8d9092ed348aa7f2aeeca474ff5169dc2679b8a15fbaa1a66f4c9fd34cb7`
- Host APK 11.18.0 (41812): SHA-256 `5633fdacf65617575c37110bab642bc80215af731abe5cab9dc7cf12963a64fa`
- These hashes identify **host** APKs, not a module build.
- 11.16.0: 170,575 DEX class definitions, 18 DEX files
- 11.18.0: 162,853 DEX class definitions, 18 DEX files
- Evidence: static DEX class definitions, prototype and field comparisons. Does not imply dynamic LSPosed success.

## Root-cause counterexample (confirmed)

`Helper.findClass(loader, "com.zhihu.android.app.mercury.web.", 0, 2, ...)`
searched `i = 0..51`. In 11.16.0 the required `WebViewClient`
subclass was `mercury.web.ad`, but it is `mercury.web.b1` in
11.18.0. The numbered encoding maps `b1` to index **53**, outside
the original range. `Helper.initSharedClasses()` then threw
`ClassNotFoundException`, preventing **all hooks** from initializing.
This is a concrete counterexample to the assumption that all
obfuscated host names stay in a fixed 52-name window.

Fix: direct fast-path candidates + bounded semantic fallback, and
optional shared dependencies that cannot abort global startup.

## Properties and status

| ID | Invariant | Verification | Status |
|----|-----------|--------------|--------|
| C01 | A missing optional host class cannot disable unrelated hooks | `Helper.initSharedClasses` isolates each optional dependency; per-Hook failure isolation | Code-level invariant; Android runtime still required |
| C02 | Short-name encoders are injective for indices 0..4095 | 4,096-element set uniqueness tests for each encoder | JVM property test |
| C03 | `b1` is excluded from a 52-candidate scan, found in a 54-candidate scan | Explicit regression fixture with named class `b1` | JVM regression test |
| C04 | Candidate lookup returns no class unless the structural matcher accepts it | Matcher is evaluated before return; rejection test | Code inspection + JVM test |
| C05 | Failed class lookups return null without throwing `ClassNotFoundException` | Absent-symbol test | JVM test |
| C06 | Candidate lookup has a finite budget | Search rejects negative or over-4096 counts | JVM test |
| L01 | No advertisement means no list allocation | `ListFilters.withoutType` returns original reference | JVM property test |
| L02 | Input list is never mutated (including unmodifiable input) | Filter copies only on first excluded element; 2,000 randomized trials | JVM property test |
| L03 | Relative order and object identity of non-ad elements are preserved | Iterate left-to-right, append only retained references; randomized oracle | JVM property test |
| L04 | Ad subclasses are removed | `Class.isInstance`, subtype test | JVM test |
| L05 | Filtering twice yields same elements (idempotence) | Follows immediately from L01/L03/L04 | Mathematical proof below; should retain runtime regression tests |
| R01 | Response hooks must match response return types | `AnswerAd` matches `WebResourceResponse` and exact arguments | Static code audit |
| A01 | Partial host API renames do not discard unrelated refresh methods | Each AutoRefresh candidate looked up independently, return type validated | DEX comparison + source audit |
| F01 | Fullscreen enter and exit paths are distinct | 11.18.0 DEX: `c.invoke -> e.a -> e.i -> e.f`; `d.invoke -> e.b -> e.j -> e.g` | Static call graph; semantics need on-device confirmation |
| N01 | Navigation ID getter must return String with no arguments | Explicit `getItemId()` preferred; fail closed on ambiguity | Source audit + DEX |
| P01 | App update cannot guarantee every host method stays compatible | 11.16.0 vs 11.18.0 show changed/removed symbols | Proven counterexample |

### Proof sketch for L01-L05

Let input list be `x[0..n-1]`; define predicate `P(v)` =
`excluded.isInstance(v)`. The loop maintains the invariant that if
a copy exists, it consists exactly of elements `x[0..i-1]`
for which `!P`, in the same order. Before the first removal the
unmodified input prefix is copied once. At each subsequent step a
matching item is skipped and any other item appended. Induction
establishes that the output is the stable filter of `x`. Neither
`remove` nor `set` is ever invoked on the input list, establishing
nonmutation. If no item matches, the copy is never allocated and the
original list is returned. After filtering no output item satisfies P,
so applying the filter again returns the same output reference.
(The proof assumes `excluded.isInstance` and item references do
not change during a call; concurrently mutating inputs are outside
the contract.)

### Proof sketch for C02-C06

`numbered(i)` encodes remainder `r=i mod 26` as one letter
and quotient `q=floor(i/26)` as either no suffix (q=0) or decimal
`q-1`. Since `(q,r)` uniquely determines `i`, the encoding is
injective. `letters(i)` is bijective base-26 with digits a..z
and no leading zero representation, therefore unique for
nonnegative indices. `find` returns a class only after a successful
`matcher.matches` test. Its loops have explicit upper bounds,
and caught missing symbols allow fallback, so no unbounded DEX scan
is needed for these lookups.

**Not proven:** semantic correctness of every hook, performance on
actual devices, no side effects from modifying host UI state, or
future support for any possible obfuscator. Structural matching can
produce false semantic positives if two classes share all matched
features. The only adequate evidence for those properties is
differential runtime testing.

## Performance methodology (do not invent a 100x speedup)

Prior code searched up to 52 numbered/alphabetic candidates then could
abort startup. The new known-version fast path resolves a supported
WebViewClient candidate in one or two name probes; fallback remains
bounded at 260 index slots. This reduces *lookup probes*, not
necessarily whole-app wall time.

A **100x end-to-end speedup** cannot be claimed without a baseline.
Measure on the same Android device, host version, enabled features,
account and cache state: 30 warm and 10 cold starts; P50/P95
startup time; feed-frame duration/1% low; memory; battery/power.
Measure both with no optional features and with normal feature sets.
A cross-version 11.18 compatible build needs runtime validation.

### Why removing 50% of code is not a proven safe goal

The repository contains independent hooks, resources, preferences,
native integration and build configuration. Delete-by-percentage does
not preserve behavior. Consolidation is justified where the same
semantics can be tested in isolation: feed/comment ad filters now
share `ListFilters`. Removing the rest requires coverage and
a proven equivalence relation for each removed feature, which is
currently unavailable. No arbitrary code-deletion quota should
override regression safety.

## Test execution

- `./gradlew testDebugUnitTest`: portable JVM properties (C02-C06,
  L01-L04). The legacy `HookTest` is Android-runtime integration
  code and is **skipped** on a pure JVM; it must not be reported as passed.
- `./gradlew assembleRelease`: compilation, packaging and native linkage.
- Live test: LSPosed on Android + official Zhihu 11.16.0/11.18.0,
  verify each of 31 hooks and collect `[Zhiliao]` logs.
- Update the DEX snapshot and re-run the properties for each new host APK.

No automatic module update guarantee is implied by these tests.

### Feed list traversal and retention

For a stable, correctly implemented input List and an exclusion type, before
the first match the untouched input prefix is entirely retained. At the first
match the algorithm copies precisely that prefix. Thereafter its builder
equals the retained subsequence of the processed prefix: a matching item
leaves it unchanged, and any other item is appended once by reference.
Induction yields order, reference identity, no input mutation and idempotence.
No match returns the original list object. FeedBatchFilter also returns the
original if filtering alone would turn a nonempty host page into an empty one.
Those guarantees do not cover concurrent mutation or unusual iterator contracts.

The former indexed loop is a counterexample to linear traversal:
a sequential LinkedList of n items needs sum(min(i, n-1-i)) link traversals
for indexed reads alone. The sequential implementation visits at most 2n items with two iterators.
Lists declaring RandomAccess keep the original index-and-bulk-copy path:
an iterator-only trial was slower for large array-backed lists.
Both are O(n) for the corresponding standard JDK list implementations.
The old loop fails the sequential-list regression immediately. Property tests
now check order, identity, input integrity and idempotence on both list kinds.
The benchmark for this change is an isolated JVM data-structure comparison,
not an Android launch, frame time, or energy measurement.
