# P0: Zhihu 11.18 首页不能下拉、加载转圈、无法上拉分页

**Host:** 知乎 11.18.0 (41812); **affected module:** 26.12.08 CrossVersion Engineering Beta.  
**Hotfix branch:** `hotfix/home-feed-refresh-11.18`.

## User-visible symptoms

- 首页下拉没有进入正常刷新流程
- 下拉后持续显示加载动画，没有完成或错误收尾
- 信息流向上滚动到列表底部后不能正常加载后续页

These are three observable symptoms, not three proven independent runtime faults.
They can all arise from interfering with the host's feed request/completion state machine.

## Confirmed Zhihu 11.18.0 DEX findings

Direct parsing of the user-supplied 11.18.0 (41812) APK establishes:

- `FeedFragment.postRefreshSucceed(ZHObjectList): void` exists, and the old AutoRefresh Hook targets it.
- `FeedFragment.refresh(boolean): void` exists, and the old Hook forcibly rewrote its argument.
- There is **no** declared `FeedFragment.a(boolean, *)` method matching the old state-reset heuristic. Therefore `ui2_refreshWithType` remains null, no reset hook is installed, and after the first success callback for a fragment, the next callback is suppressed by `refreshSucceededByFragment.put(fragment, true)`. This is a **deterministic control-flow counterexample** when `switch_autorefresh` is enabled.
- `BaseTabChildFragment.returnTopOrRefresh(boolean): int` exists and was also previously short-circuited.
- `FeedAutoRefreshManager.E(long,int,gx1/l,rb0/m): void` exists but its name is obfuscated; the hotfix declines to guess that it is a safe auto-only scheduler.
- The old `fetchFeed` hook searches classes under `com.zhihu.android.app.feed.ui2.feed.a.*`, which are absent in this APK. Therefore its null-nextUrl path is **confirmed dangerous in code but not evidenced as an active 11.18.0 hook**, and should not be presented as the specific runtime cause.

The observed app freeze still needs the user's switch settings or a LSPosed trace for device-specific confirmation; the callback state-machine defect is established independently by static source+DEX analysis.

## Root-cause code audit (source-confirmed)

### P0-01: manual and first-page requests were canceled

`AutoRefresh.hook()` previously looked for an obfuscated `FeedRemoteDataSource` method and intercepted it:

```java
String nextUrl = (String) Params_nextUrl.get(params);
if (nextUrl == null) param.setResult(null);
```

**Potential counterexample:** a first-page or pull-to-refresh request can legitimately have no
next-page URL. The old predicate would treat that valid request as a cancellation if its
obfuscated target were found; the target package was not found in the 11.18 APK.
If the target API expects an Observable/Single/Future or a result consumed by
the loading UI, returning null can keep the loader stranded or cause a downstream
exception.

**Fix:** remove *all* `fetchFeed` interception from AutoRefresh.
Only match a positively identified `FeedAutoRefreshManager.tryRefresh`
scheduler by owner, method name, four argument types and void return. If
the host changes its scheduler signature, do nothing and log a safety notice.

**Executable tests:** `FeedRefreshPolicyTest`; source-invariant CI guard.

### P0-02: completion callbacks were swallowed

The former `AutoRefresh.ui2_postRefreshSucceed` Hook used:

```java
if (Boolean.TRUE.equals(refreshSucceededByFragment.put(fragment, true)))
    param.setResult(null);
```

**Counterexample:** refreshing a fragment twice when the obfuscated
`ui2_refreshWithType` reset method was absent or not invoked. The second
successful completion is discarded; the user sees a spinner that is not closed.

**Fix:** never Hook a feed fragment's `postRefreshSucceed` or intercept
manual `refresh()`/restore-to-top methods. Automatic scheduling and manual
completion must be independently controlled.

**Executable tests:** source-invariant safety contract and verified-scheduler
unit tests. Actual end-of-spinner behavior requires Android instrumentation.

### P0-03: shared paging fragment received wrong reflection target type

`FeedAd` installed `postRefreshSucceed` on the base paging fragment, then
unconditionally accessed `FeedList.data` on its argument.

**Counterexample:** the same base fragment is used by a non-`FeedList`
response. `Field.get` throws `IllegalArgumentException`; now
`FeedList.isInstance` is checked before access and a concrete list type
check is done before assigning the filtered result.

**Test:** source invariant; needs integration test for host UI callbacks.

### P0-04: filtering a nonempty page into an empty page can stop pagination

Previously any list of `FeedAdvert` objects could be reduced to zero items.
The host's pagination cursor and adapter insertion count may become
inconsistent (the server still had a page, while the UI received no entries).

**Fix:** `FeedBatchFilter.withoutAdsSafely`: if the input is nonempty and
every item matches the ad predicate, pass through the original page unchanged,
preferring a possible visible sponsored item over a frozen home feed.
Mixed pages continue to have their ad entries removed.

**Executable tests:** `FeedBatchFilterTest`, including 5,000 deterministic
randomized pages, immutable collections, identity/order and zero-page guards.

### P0-05: default feed ad removal entered the JSON deserializer

`CustomFilter` previously considered the default `switch_feedad=true`
a reason to process every deserialized homepage card, and could return
`null` for the `SvipActivity` card.

**Fix:** remove the default ad switch from parser-level filtering. Ordinary
feed ads are handled at the safer, typed list boundary.
Explicit custom regex/video/article/pin filters are still separately enabled.

**Test:** source guard forbids `switch_feedad` inside `CustomFilter`.

### P1-06: top-hot card deserializer returned null

`FeedTopHotBanner` intercepts an inherited base Jackson
`deserialize()` method with `param.setResult(null)`.
This is not known to preserve host result contracts.

**Fix:** on modern feed hosts (version code >=41605), quarantine this unsafe
interception; intentionally temporarily degrade **only** `隐藏推荐页置顶热门`.
It will show the widget rather than risk blocking the feed. Log the decision.

**Test:** static gate. A verified list-level implementation should replace
this quarantine after on-device tests.

### P1-07: hot list header injection assumed all callback payloads were RankFeedList

`HeadZoneBanner` now checks `head_zone.getDeclaringClass().isInstance(param.args[0])`
and argument count before writing; prevents reflective type mismatch.

## Risk assessment and current confidence

| Hypothesis | Source evidence | Runtime confirmation |
| --- | --- | --- |
| P0-01 cancellation of valid first-page requests | **Confirmed dangerous predicate and code path** | Requires LSPosed trace and enabled setting |
| P0-02 suppressed repeat completion callback | **Confirmed dangerous predicate and code path** | Requires LSPosed trace and enabled setting |
| P0-03 wrong response type to FeedList field | **Confirmed no type guard** | Requires concrete response type in trace |
| P0-04 all-ad page became empty batch | **Confirmed list filtering behavior** | Host handling of empty batches requires trace |
| P0-05 default parser-level null | **Confirmed by source** | Host handling of null requires trace |
| P1-06 parse-time top-hot null | **Confirmed by source** | Enabled setting and actual host path unverified |
| P1-07 header field type mismatch | **Confirmed missing guard** | Target screen path unverified |

**We have not run the user's phone or observed LSPosed logs in this session.**
These are grounded source defects and causal mechanisms, not falsified claims
of a completed reproduction on their device.

## Device acceptance protocol

1. Install hotfix. If APK signature differs, uninstall only the old module,
   then install hotfix and reenable Zhihu as the LSPosed scope.
2. With `禁止自动刷新` **off**, repeat pull-to-refresh, loading completion,
   up-scroll to end, automatic load-more and switching between three feed tabs
   at least 10 times each.
3. Turn `禁止自动刷新` **on** and repeat. If no exact
   `FeedAutoRefreshManager.tryRefresh` method matches, the automatic feature
   deliberately fails open and logs a safety warning.
4. Enable `去信息流广告` alone. Check mixed organic/ad and ad-only pages.
5. Enable each custom video/regex/card filter separately. Ensure refresh,
   load-more and view navigation still complete.
6. Enable `隐藏推荐页置顶热门` and confirm the modern
   parser-level null hook does **not** run.
7. Capture timestamped LSPosed logs plus a short screen recording if any
   loading/gesture regression remains. Correlate with host feed request
   and completion signals; do not rely on JVM tests to assert UI success.

## Release gate

`./gradlew testDebugUnitTest` + Python static source checks +
`assembleRelease` + APK/Xposed integrity must succeed.
The build is **CI verified** but must remain a **candidate hotfix**
until the above on-device acceptance has completed.

**Not fixed by this emergency patch:** fully verified content-specific custom
filtering after deserialization, device-specific gesture conflicts caused by
other LSPosed modules, network/server-side loading failures, and end-to-end
frame rate / power benchmarks.
