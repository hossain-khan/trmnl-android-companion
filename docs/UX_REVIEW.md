# TRMNL Companion | UI and motion review

**Design proposal · Android · 25 December 2026**<br>
[Interactive edition](UX_REVIEW.html) · [Design system](DESIGN.md) · [Developer guide](DEVELOPMENT.md)

Make the miniature TRMNL display the thread connecting setup, pairing and sync. Let it acknowledge a meaningful change, then go quiet. Start by making the next action obvious when a newly paired user has nothing enabled.

**Evidence.** This review pairs 22 light-mode screenshots and selected dark-mode examples from v0.3.0 with a source review at `184499f`. The screenshots document that build. The drawings below are proposed details with illustrative data. No device testing, user research or frame measurements informed the priority ratings. Recheck the current branch before implementation.

**Keep** the warm paper and obsidian surfaces, bundled TRMNL Sans, outlined cards, restrained vermilion, source-specific icon colors and tabular numbers. Onboarding and About already show how expressive this app can be. Bring that care to the everyday dashboard, permission return and sync result. Keep rich charts on the physical display.

## Roadmap

Pick one ID at a time. P0 covers the first successful sync, P1 improves clarity and trust, P2 adds supporting detail and P3 is optional. Effort is relative and includes state handling and tests. For a small first change, fix the notification disclosure in R05 or the loading state in R04.

| ID | Opportunity | Priority | Impact | Effort | Status |
|---|---|---|---|---|---|
| R01 | [Sync feedback](#r01-sync-feedback) | P0 | Very high | Medium | Done (#59, v0.7.0) |
| R02 | [Pairing confirmation](#r02-pairing-confirmation) | P0 | Very high | Medium | Done (#61, v0.7.0) |
| R03 | [A guided dashboard](#r03-a-guided-dashboard) | P0 | Very high | Low-medium | Done (#60, v0.7.0) |
| R04 | [Responsive source cards](#r04-responsive-source-cards) | P1 | High | Low-medium | Done (#62, v0.7.0) |
| R05 | [Permission return and disclosure](#r05-permission-return-and-disclosure) | P1 | High | Medium | Done (#66, v0.8.0) |
| R06 | [What gets shared](#r06-what-gets-shared) | P1 | Very high | Medium | Done (#63, v0.7.0) |
| R07 | [Gateway explanation](#r07-gateway-explanation) | P2 | Medium-high | Low-medium | Done (#70, v0.8.0) |
| R08 | [Privacy at a glance](#r08-privacy-at-a-glance) | P2 | Medium | Low | Done (#67, v0.8.0) |
| R09 | [Activity and empty states](#r09-activity-and-empty-states) | P1 | High | Low-medium | Done (#68, v0.8.0) |
| R10 | [Sync settings](#r10-sync-settings) | P2 | Medium | Low-medium | Done (#71, v0.8.0) |
| R11 | [Onboarding as a sequence](#r11-onboarding-as-a-sequence) | P2 | Medium | Medium-high | Open |
| R12 | [About and the e-paper effect](#r12-about-and-the-e-paper-effect) | P3 | Delight | Low | Open |

**Suggested sequence.** Establish a reliable loading state in R04 before R03. Use R03's dashboard destination for R02. Prototype R01 independently with fake results, then connect it to real outcomes. R05 and R06 share copy and consent checks. R07 can supply artwork for R08 and R11. Each item can ship separately with a static fallback.

## R01 Sync feedback

**P0 · Very high impact · Medium effort**

![Concept for sync feedback](ux/01.svg)

**Current screens**  [dashboard synced](../project-resources/screenshots/pixel-11-pro-2026.12.25-v0.3.0-light/19_dashboard_synced.png) · [dashboard paired](../project-resources/screenshots/pixel-11-pro-2026.12.25-v0.3.0-light/11_dashboard_paired.png)

**Code and tests**  [DashboardScreen.kt](../feature/dashboard/src/main/kotlin/us/trmnl/companion/feature/dashboard/DashboardScreen.kt) · [SyncScheduler.kt](../core/sync/src/main/kotlin/us/trmnl/companion/core/sync/SyncScheduler.kt) · [SyncEngine.kt](../core/sync/src/main/kotlin/us/trmnl/companion/core/sync/SyncEngine.kt) · [CompanionSyncWorker.kt](../core/sync/src/main/kotlin/us/trmnl/companion/core/sync/CompanionSyncWorker.kt) · [TrmnlComponents.kt](../core/ui/src/main/kotlin/us/trmnl/companion/core/ui/components/TrmnlComponents.kt) · [AboutAppScreen.kt](../feature/privacy/src/main/kotlin/us/trmnl/companion/feature/privacy/AboutAppScreen.kt) · [DashboardPresenterTest.kt](../feature/dashboard/src/test/kotlin/us/trmnl/companion/feature/dashboard/DashboardPresenterTest.kt) · [SyncEngineTest.kt](../core/sync/src/test/kotlin/us/trmnl/companion/core/sync/SyncEngineTest.kt)

**Today.** `PairingStatusCard` swaps a sync icon for a spinner. The dashboard shows a snackbar from a string, and the display illustration reflects pairing. A result can be easy to miss after the user looks away.

**Proposed interaction.** Keep the button width stable. Compress on press, rotate its icon while sending, and allow one short row of pixels to travel toward the display. Keep navigation available. On acceptance, sweep a narrow dithered strip across only the miniature screen, draw a check and settle within 600-800 ms. Use one light confirmation haptic for a user-initiated success if enabled.

| Observed outcome | Visible response |
|---|---|
| Enqueued or running | Disable duplicate requests. Show "Syncing…" with indeterminate progress. |
| New summary accepted | "Sent to gateway" and a single ink sweep. Physical refresh is unconfirmed. |
| All accepted data unchanged | "Up to date" with a check only. |
| No eligible source or no data | Offer setup or explain the empty snapshot. No success effect. |
| Mixed success and failure | Keep the last valid display. Identify the affected source and link to its details. |
| Retry scheduled | Explain the retry. Preserve the previous display and respect backoff. |
| Revoked or replaced pairing | Cancel stale feedback. Show re-pair guidance only for the affected pairing. |

**Implementation.** Inspect `SyncRunOutcome`, `formatManualSummary` and `observeManualSyncRunning()`. The running flag ending cannot prove success. Expose a typed manual result associated with the current run and pairing through the existing worker/repository boundary. Avoid parsing localized snackbar text. A manual upload can increment both `syncedCount` and `unchangedCount`. Check failures and zero work first. Keep any new result metadata minimal and clear it on pairing reset. Drive a single `rememberTransition` from presentation state, with an event identity for one-shot acknowledgment. Reuse the geometry in `TrmnlDisplayIllustration` and borrow the About renderer's dithering without its loop.

**Acceptance.** Fake all table rows, two consecutive successes, a late result after re-pair and a fast completion before the running flag renders. Rotate mid-sync and revisit the screen. Only a fresh matching success animates once. A background run updates timestamps quietly. No artificial wait, second upload or claim that the physical screen refreshed.

## R02 Pairing confirmation

**P0 · Very high impact · Medium effort**

![Concept for pairing confirmation](ux/02.svg)

**Current screens**  [pairing](../project-resources/screenshots/pixel-11-pro-2026.12.25-v0.3.0-light/06_pairing.png) · [manage paired](../project-resources/screenshots/pixel-11-pro-2026.12.25-v0.3.0-light/12_manage_paired.png)

**Code and tests**  [PairingScreen.kt](../feature/pairing/src/main/kotlin/us/trmnl/companion/feature/pairing/PairingScreen.kt) · [PairingPresenterTest.kt](../feature/pairing/src/test/kotlin/us/trmnl/companion/feature/pairing/PairingPresenterTest.kt) · [OnboardingScreen.kt](../feature/dashboard/src/main/kotlin/us/trmnl/companion/feature/dashboard/OnboardingScreen.kt) · [DashboardScreen.kt](../feature/dashboard/src/main/kotlin/us/trmnl/companion/feature/dashboard/DashboardScreen.kt) · [OnboardingArtwork.kt](../feature/dashboard/src/main/kotlin/us/trmnl/companion/feature/dashboard/OnboardingArtwork.kt)

**Today.** Success saves credentials, resets pairing-specific state, schedules work and immediately calls `navigator.pop()`. Manage still shows the complete scan form underneath an existing connection.

**Proposed interaction.** After a genuine new pairing, draw one dotted path from phone to display, finish with a check and show "You're connected!" on the destination card. Make the next action available immediately. Collapse re-pair controls behind "Pair another device" for connected users. Preserve explicit disconnect access. A valid paste can change the input's trailing affordance. For invalid codes use an inline explanation, optionally one small nudge.

**Implementation.** Keep the current credential save, reset and scheduler order. Deliver a consumable Circuit navigation result or equivalent one-shot event to the dashboard. Distinguish initial credential restoration from a new success. Onboarding already resets the root before opening pairing. Use the same outcome for QR and manual entry, with the normal connected card as fallback. Never render the real code in artwork or retain it for replay.

**Acceptance.** Test QR, paste, manual entry, cancellation, invalid code, rate limit, re-pair and Back from both entry paths. No celebration on failure or cold launch. One successful attempt schedules work once. The destination remains usable with motion disabled and with an existing enabled source.

## R03 A guided dashboard

**P0 · Very high impact · Low-medium effort**

![Concept for a guided dashboard](ux/03.svg)

**Current screens**  [dashboard unpaired](../project-resources/screenshots/pixel-11-pro-2026.12.25-v0.3.0-light/05_dashboard_unpaired.png) · [dashboard paired](../project-resources/screenshots/pixel-11-pro-2026.12.25-v0.3.0-light/11_dashboard_paired.png) · [dashboard hc foreground only](../project-resources/screenshots/pixel-11-pro-2026.12.25-v0.3.0-light/15_dashboard_hc_foreground_only.png)

**Code and tests**  [DashboardScreen.kt](../feature/dashboard/src/main/kotlin/us/trmnl/companion/feature/dashboard/DashboardScreen.kt) · [DashboardPresenterTest.kt](../feature/dashboard/src/test/kotlin/us/trmnl/companion/feature/dashboard/DashboardPresenterTest.kt) · [SyncEngine.kt](../core/sync/src/main/kotlin/us/trmnl/companion/core/sync/SyncEngine.kt) · [SyncPreferencesRepository.kt](../core/sync/src/main/kotlin/us/trmnl/companion/core/sync/SyncPreferencesRepository.kt)

**Today.** A freshly connected user can tap "Sync Now" with both sources off, then receive a prompt to enable a source. Put that guidance before the tap.

**Proposed interaction.** Keep one primary button in the status card. Use the existing source cards as the destination for setup. A compact, optional checklist marks pairing, one enabled source and the first accepted summary. Collapse it after success for this pairing. Never require both sources.

| First matching condition | Primary action |
|---|---|
| Pairing or required metadata unresolved | Reserve space and show "Checking…" |
| Unpaired or confirmed revocation | Pair Display |
| Manual work active | Syncing… (disabled) |
| Nothing enabled | Choose Data Sources, scroll and focus the source section |
| Enabled but no manually eligible source | Finish Setup, open affected settings or explain unavailability |
| Automatic retry pending | Explain the scheduled retry and avoid duplicate work |
| Recoverable failure with no retry pending | Retry Sync |
| Eligible, no successful upload yet | Send First Summary |
| Otherwise | Sync Now |

**Implementation.** Derive an action enum in a pure presenter helper from resolved credentials, metadata, worker state and source status. `BackgroundPermissionMissing` allows a manual sync. An unavailable second source must not block the first. Use pairing-scoped success evidence such as any retained `lastSyncEpochMs`, including disabled sources. Confirm reset semantics. Do not infer first use from clearable history. If retry status is unavailable, avoid speculative retry copy.

**Acceptance.** Test every row, foreground-only access, one eligible plus one blocked source, clear history, disconnect and reconnect. Choosing sources changes focus without enabling anything. The completed checklist stays gone across rotation and restart for the same pairing.

## R04 Responsive source cards

**P1 · High impact · Low-medium effort**

![Concept for responsive source cards](ux/04.svg)

**Current screens**  [dashboard hc foreground only](../project-resources/screenshots/pixel-11-pro-2026.12.25-v0.3.0-light/15_dashboard_hc_foreground_only.png) · [dashboard synced](../project-resources/screenshots/pixel-11-pro-2026.12.25-v0.3.0-light/19_dashboard_synced.png)

**Code and tests**  [DashboardScreen.kt](../feature/dashboard/src/main/kotlin/us/trmnl/companion/feature/dashboard/DashboardScreen.kt) · [TrmnlComponents.kt](../core/ui/src/main/kotlin/us/trmnl/companion/core/ui/components/TrmnlComponents.kt) · [DashboardPresenterTest.kt](../feature/dashboard/src/test/kotlin/us/trmnl/companion/feature/dashboard/DashboardPresenterTest.kt) · [SyncSource.kt](../core/sync/src/main/kotlin/us/trmnl/companion/core/sync/SyncSource.kt)

**Today.** The presenter initializes statuses with an empty map and substitutes `PermissionRequired` for missing entries. That can briefly show an incorrect warning. Permission availability and the user's enabled switch represent different facts.

**Proposed interaction.** Reserve a neutral "Checking…" pill on first load. On later refreshes retain valid status while checking. Let a heart outline fill and settle or a clock hand tick once after a confirmed enable. Transition pill text and tone together. Crossfade the timestamp. Expand error text beneath the description without shifting the switch.

**Implementation.** Model unresolved status in dashboard UI state. Keep the domain SPI unchanged if possible. Disable unresolved toggles while keeping details accessible. Key each card by `SyncSourceId`. Use `AnimatedContent` keyed by meaningful status, render the lambda's target and animate semantic colors. Use `AnimatedVisibility` for error removal. Avoid animating initial hydration, scroll re-entry or a denied toggle.

**Acceptance.** Delay the fake status reader, resume twice, revoke permission and retry. No warning before resolution. Switch and card have distinct accessible actions. A changed timestamp never replays the icon. Verify long errors and unavailable reasons at large font sizes.

## R05 Permission return and disclosure

**P1 · High impact · Medium effort**

![Concept for permission return and disclosure](ux/05.svg)

**Current screens**  [health connect ungranted](../project-resources/screenshots/pixel-11-pro-2026.12.25-v0.3.0-light/13_health_connect_ungranted.png) · [screen time ungranted](../project-resources/screenshots/pixel-11-pro-2026.12.25-v0.3.0-light/14_screen_time_ungranted.png) · [health connect foreground only](../project-resources/screenshots/pixel-11-pro-2026.12.25-v0.3.0-light/16_health_connect_foreground_only.png) · [screen time ready](../project-resources/screenshots/pixel-11-pro-2026.12.25-v0.3.0-light/17_screen_time_ready.png) · [health connect ready](../project-resources/screenshots/pixel-11-pro-2026.12.25-v0.3.0-light/20_health_connect_ready.png)

**Code and tests**  [HealthConnectSettingsScreen.kt](../source/health-connect/src/main/kotlin/us/trmnl/companion/source/healthconnect/HealthConnectSettingsScreen.kt) · [ScreenTimeSettingsScreen.kt](../source/screen-time/src/main/kotlin/us/trmnl/companion/source/screentime/ScreenTimeSettingsScreen.kt) · [ScreenTimeCollector.kt](../source/screen-time/src/main/kotlin/us/trmnl/companion/source/screentime/ScreenTimeCollector.kt) · [ScreenTimePayload.kt](../source/screen-time/src/main/kotlin/us/trmnl/companion/source/screentime/ScreenTimePayload.kt)

**Today.** Both sources can enable automatically after access is newly granted. The usage disclosure and "Included Summary Fields" omit the notification count present in the collector and preview. The current "Not granted" warnings can also make deliberate choices look like failures.

**Proposed interaction.** Explain the enable behavior before leaving the app. Add "Notification count" with "Total only, no notification text" to both the explanation and field list. Replace "Keyguard dismiss events" with plain language such as "Times you unlocked your phone". On return show "2 metrics enabled" and animate only newly granted rows. Give unselected optional metrics neutral text. Keep missing required access and foreground-only limitations explicit. Make Manage secondary once access is available.

**Implementation.** Compare resolved permission sets before and after the user-initiated request. Keep `ON_RESUME` refresh and existing enable policy. Check OS access and saved enablement separately before claiming sync is active. Reveal the local preview action with `AnimatedVisibility`. Never launch collection merely to animate a grant. Keep the background permission request optional.

**Acceptance.** Cover cancel, deny, partial grant, full grant, usage access return, revocation and repeated resume. A previously disabled source stays off on an unchanged grant. No stale values survive revocation. Verify the disclosure against serialized keys, including a nonzero notification count. No full-access score or pressure to grant more.

## R06 What gets shared

**P1 · Very high impact · Medium effort**

![Concept for what gets shared](ux/06.svg)

**Current screens**  [health connect json](../project-resources/screenshots/pixel-11-pro-2026.12.25-v0.3.0-light/21_health_connect_json.png) · [screen time json](../project-resources/screenshots/pixel-11-pro-2026.12.25-v0.3.0-light/18_screen_time_json.png)

**Code and tests**  [TrmnlComponents.kt](../core/ui/src/main/kotlin/us/trmnl/companion/core/ui/components/TrmnlComponents.kt) · [HealthConnectSettingsScreen.kt](../source/health-connect/src/main/kotlin/us/trmnl/companion/source/healthconnect/HealthConnectSettingsScreen.kt) · [ScreenTimeSettingsScreen.kt](../source/screen-time/src/main/kotlin/us/trmnl/companion/source/screentime/ScreenTimeSettingsScreen.kt) · [HealthSyncPayload.kt](../source/health-connect/src/main/kotlin/us/trmnl/companion/source/healthconnect/HealthSyncPayload.kt) · [ScreenTimePayload.kt](../source/screen-time/src/main/kotlin/us/trmnl/companion/source/screentime/ScreenTimePayload.kt)

**Today.** "Sync Payload Check" already offers a short summary, verified byte count, collapsible highlighted JSON and copy. Technical labels make the privacy benefit easy to miss.

**Proposed interaction.** Rename the section "What gets shared" and the action "Preview on this phone". After an explicit tap, reveal a small ledger of available totals, a local verification mark and a byte meter. Keep the JSON closed with "View exact JSON". Rotate the chevron in sync with expansion. Confirm a copy once. The values in the drawing are examples.

**Implementation.** Render summary, byte size and expandable content from the same verified snapshot. Use existing payload summaries and original serialized bytes, independent of syntax highlighting or whitespace. Derive the meter from bytes divided by 4,096 for Health Connect or 2,048 for Screen Time. Announce exact numbers, never imply a fuller meter is better. Reuse `TrmnlCollapsiblePayloadCard`. Never upload, persist or log the preview as a side effect. A later sync may collect a newer snapshot.

**Acceptance.** Check no data, revoked access, collection error, exact limit, over limit and repeat verification. Failed checks clear the old success. Omit absent metrics and distinguish zero from missing. Compare copied JSON with the snapshot and verify no network call. Keep long JSON scrollable and readable in both themes.

## R07 Gateway explanation

**P2 · Medium-high impact · Low-medium effort**

![Concept for gateway explanation](ux/07.svg)

**Current screens**  [pairing gateway expanded](../project-resources/screenshots/pixel-11-pro-2026.12.25-v0.3.0-light/07_pairing_gateway_expanded.png) · [pairing gateway info sheet](../project-resources/screenshots/pixel-11-pro-2026.12.25-v0.3.0-light/08_pairing_gateway_info_sheet.png)

**Code and tests**  [GatewayInfoSheet.kt](../feature/pairing/src/main/kotlin/us/trmnl/companion/feature/pairing/GatewayInfoSheet.kt) · [PairingScreen.kt](../feature/pairing/src/main/kotlin/us/trmnl/companion/feature/pairing/PairingScreen.kt)

**Today.** The custom gateway chevron and form already animate. The sheet's three-node diagram explains where data travels.

**Proposed interaction.** Illuminate the phone, move one small packet toward the gateway, highlight HTTPS, then redraw the display once. Leave all captions visible throughout. Label the final phase "Next refresh" so this schematic cannot be mistaken for live delivery.

**Implementation.** In `GatewayFlowDiagram` animate one normalized progress value across the existing connectors. Use local drawing coordinates and logical start/end for RTL. Tie playback to sheet presentation, cancel on dismissal and expose a single accessible description. Keep endpoint text selectable or readable. Do not issue a request.

**Acceptance.** Open, drag, dismiss midway and reopen. One pass per presentation. Large text can stack the nodes. Verify custom hosts, dark mode and reduced motion without implying support for an unverified server feature.

## R08 Privacy at a glance

**P2 · Medium impact · Low effort**

![Concept for privacy at a glance](ux/08.svg)

**Current screens**  [privacy policy](../project-resources/screenshots/pixel-11-pro-2026.12.25-v0.3.0-light/09_privacy_policy.png)

**Code and tests**  [PrivacyPolicyScreen.kt](../feature/privacy/src/main/kotlin/us/trmnl/companion/feature/privacy/PrivacyPolicyScreen.kt) · [OnboardingArtwork.kt](../feature/dashboard/src/main/kotlin/us/trmnl/companion/feature/dashboard/OnboardingArtwork.kt) · [GatewayInfoSheet.kt](../feature/pairing/src/main/kotlin/us/trmnl/companion/feature/pairing/GatewayInfoSheet.kt)

**Today.** Users meet long disclosure cards immediately after a short banner. The onboarding shield already gives privacy a recognizable symbol.

**Proposed interaction.** Lead with the shield and three short, verified commitments. Give the page scannable headings for local data, shared summaries, delivery, retention and deletion. Keep important permission explanations visible. Use the gateway diagram only if it clarifies an actual step.

**Implementation.** Reuse a static shield or one entrance stroke. Derive all color roles from the theme. Preserve policy links, legal wording and reading order. Verify claims against both source collectors and the current gateway policy before shipping. Explain the difference between disconnecting a phone and deleting remote data. Avoid promising deletion or a retention period without confirmation.

**Acceptance.** Users can locate what leaves the phone, how to stop sync and where to request deletion without playing an animation. Check TalkBack order, link targets, enlarged text and consistency with R05.

## R09 Activity and empty states

**P1 · High impact · Low-medium effort**

![Concept for activity and empty states](ux/09.svg)

**Current screens**  [sync settings activity](../project-resources/screenshots/pixel-11-pro-2026.12.25-v0.3.0-light/22_sync_settings_activity.png) · [sync settings](../project-resources/screenshots/pixel-11-pro-2026.12.25-v0.3.0-light/10_sync_settings.png)

**Code and tests**  [SyncHistoryScreen.kt](../feature/dashboard/src/main/kotlin/us/trmnl/companion/feature/dashboard/SyncHistoryScreen.kt) · [SyncSettingsScreen.kt](../feature/dashboard/src/main/kotlin/us/trmnl/companion/feature/dashboard/SyncSettingsScreen.kt) · [SyncHistoryPresenterTest.kt](../feature/dashboard/src/test/kotlin/us/trmnl/companion/feature/dashboard/SyncHistoryPresenterTest.kt) · [SyncPreferencesRepository.kt](../core/sync/src/main/kotlin/us/trmnl/companion/core/sync/SyncPreferencesRepository.kt)

**Today.** The settings preview and full history serve different purposes. Full history already distinguishes an empty log from no filter matches and offers Reset Filters. The screenshot shows the settings preview only.

**Proposed interaction.** For a truly empty log, draw a sleeping display and explain when events will appear. For no matches, use a magnifier and keep Reset Filters visible. For populated history, connect event markers with a hairline, use text for each outcome and group by local day. Expand safe error details on demand. Insert new events gently without moving a user's reading position.

**Implementation.** In `SyncHistoryRow` keep source, time, size, trigger and outcome readable. Reuse existing filters. Check the lazy list's composite key for collisions before applying `Modifier.animateItem()`. Do not use position or random IDs. Base groups on the user's time zone and retain the repository cap. Only display a scheduled retry if that state is available. Show no raw response or payload.

**Acceptance.** Test empty, filtered empty, reset, simultaneous entries, midnight, changing time zone, capped history and clear. Focus remains predictable when rows disappear. The illustration has no ongoing animation.

## R10 Sync settings

**P2 · Medium impact · Low-medium effort**

![Concept for sync settings](ux/10.svg)

**Current screens**  [sync settings](../project-resources/screenshots/pixel-11-pro-2026.12.25-v0.3.0-light/10_sync_settings.png) · [sync settings activity](../project-resources/screenshots/pixel-11-pro-2026.12.25-v0.3.0-light/22_sync_settings_activity.png)

**Code and tests**  [SyncSettingsScreen.kt](../feature/dashboard/src/main/kotlin/us/trmnl/companion/feature/dashboard/SyncSettingsScreen.kt) · [SyncScheduler.kt](../core/sync/src/main/kotlin/us/trmnl/companion/core/sync/SyncScheduler.kt) · [SyncPreferencesRepository.kt](../core/sync/src/main/kotlin/us/trmnl/companion/core/sync/SyncPreferencesRepository.kt)

**Today.** Chips select the interval and descriptive text explains the schedule. Alert settings and recent activity share the screen.

**Proposed interaction.** Animate the selected surface and crossfade the interval description. Optionally turn a small clock hand once. Reveal alert guidance when enabled and update the background-access pill on return. Animate cleared rows only after the clear succeeds.

**Implementation.** Keep existing intervals, scheduler constraints and persistence. Measure chip positions before sliding a shared indicator. When text wraps, use a per-chip color transition. Key the description to the actual saved interval. Show only approximate cadence. Offer Undo only if the repository can restore entries safely across concurrent writes and pairing changes. Otherwise retain existing clear behavior.

**Acceptance.** Tap multiple frequencies quickly and compare the last selection against persisted state and scheduled work. Exercise 200% fonts, RTL, background restrictions and a new event during clear. Recomposition never reschedules work.

## R11 Onboarding as a sequence

**P2 · Medium impact · Medium-high effort**

![Concept for onboarding as a sequence](ux/11.svg)

**Current screens**  [onboarding welcome](../project-resources/screenshots/pixel-11-pro-2026.12.25-v0.3.0-light/01_onboarding_welcome.png) · [onboarding sources](../project-resources/screenshots/pixel-11-pro-2026.12.25-v0.3.0-light/02_onboarding_sources.png) · [onboarding privacy](../project-resources/screenshots/pixel-11-pro-2026.12.25-v0.3.0-light/03_onboarding_privacy.png) · [onboarding ready](../project-resources/screenshots/pixel-11-pro-2026.12.25-v0.3.0-light/04_onboarding_ready.png)

**Code and tests**  [OnboardingScreen.kt](../feature/dashboard/src/main/kotlin/us/trmnl/companion/feature/dashboard/OnboardingScreen.kt) · [OnboardingArtwork.kt](../feature/dashboard/src/main/kotlin/us/trmnl/companion/feature/dashboard/OnboardingArtwork.kt)

**Today.** The bridge, breathing shield, page indicators and action transitions already provide motion. Preserve the copy, skip path and replay behavior. Spend effort on continuity between the four illustrations.

**Proposed interaction.** Move one packet to the display, compress example summaries into a size badge, trace the shield and finally resolve an illustrative QR pattern into a connected icon. Label all sample values clearly. The last page previews a future connection and must not claim the device is paired.

**Implementation.** Reuse the current page state. Key artwork by page identity and read the target page inside `AnimatedContent`. Start a short entrance on the settled page, cancel outgoing effects and avoid competing infinite loops. Anchor the display consistently before considering a shared element transition. No camera, actual QR data or new permission is needed.

**Acceptance.** Test rapid forward and back navigation, Skip, dashboard exploration, pairing and replay from Settings. Check outgoing and incoming content during overlap. The last page remains actionable throughout and replay preserves real setup state.

## R12 About and the e-paper effect

**P3 · Delight impact · Low effort**

![Concept for about and the e-paper effect](ux/12.svg)

**Code and tests**  [AboutAppScreen.kt](../feature/privacy/src/main/kotlin/us/trmnl/companion/feature/privacy/AboutAppScreen.kt) · [TrmnlComponents.kt](../core/ui/src/main/kotlin/us/trmnl/companion/core/ui/components/TrmnlComponents.kt)

**Today.** `AnimatedTrmnlAboutFrame` draws animated bars, a pulsing status dot and a tap refresh. Its recurring dither sequence begins after a roughly 4.2 second delay. This recommendation comes from source review. There is no About screenshot in the reviewed set.

**Proposed interaction.** Keep the strong e-paper effect as an intentional tap response. Replace repeated flashes with one low-contrast sweep, then rest. An optional Easter egg could cycle through original pixel patterns on subsequent taps.

**Implementation.** Separate static frame geometry from refresh progress. Extract only the drawing code R01 also needs. Cancel or restart the previous pass on another tap. Remove periodic glitch work and keep a labeled accessible action if the frame is interactive. Use a static pattern change at zero motion.

**Acceptance.** Leave the page idle for 30 seconds with no recurring flash. Tap rapidly, navigate away mid-pass and return. No queued animations, lingering work or changes to real sync data.

## Motion and visual specifications

Use [DESIGN.md](DESIGN.md) and the existing [Theme.kt](../core/ui/src/main/kotlin/us/trmnl/companion/core/ui/theme/Theme.kt). The windows below are starting points for prototypes. Prefer `MaterialTheme.motionScheme` for standard interactions. Springs can settle at different times. Keep long-running work independent of motion.

| Interaction | Starting window | Compose approach |
|---|---|---|
| Button press | 80-120 ms | Built-in expressive press behavior or scale toward 0.98 without shrinking the hit area |
| Status tone | 150-200 ms | `animateColorAsState` with semantic theme roles |
| Status or label change | 200-300 ms | `AnimatedContent` or `Crossfade`, keyed by visual identity |
| Reveal details | 250-350 ms | `AnimatedVisibility` for removal, `animateContentSize` for retained content |
| Confirmation | 350-500 ms | Draw a check path with `Animatable` on a fresh result |
| Ink refresh | 500-800 ms | `rememberTransition` and a clipped `Canvas` sweep |
| Pair or first sync | 700-1,000 ms | Coordinate the whole sequence within this window, including its check |

**Visual construction.** Use 16 dp phone margins, 24 dp on expanded screens, 600 dp maximum content width, 12 dp between cards and 16 dp internal padding. Keep 12 or 16 dp corners, 1 dp outlineVariant borders and pill actions. Limit primary vermilion to one main action per screen. Use the existing 42 dp icon plate with a 20 dp glyph. Retain rose for health, lavender for usage, sand for pairing and sage for privacy. Use semantic success, warning and error roles, plus text and icons. The SVGs show relationships and sample content. Use Android theme tokens for actual rendering.

**Suggested shared pieces.** Start with `TrmnlDisplayIllustration`, `TrmnlStatusPill` and `TrmnlCollapsiblePayloadCard`. If reuse emerges, extract a display face, check path, empty-state illustration or data-flow diagram into `:core:ui`. Accept a caller modifier, immutable visual state and optional action. Keep domain logic, strings with business meaning and event consumption in features. Keep source modules independent. No additional animation dependency is anticipated.

**Motion safety.** No full-screen inversion, autonomous flashing, endless dashboard loops, confetti or artificial loading delays. Honor the system animation scale, including custom delays and loops. At zero motion show final content immediately. Use haptics sparingly on deliberate actions, respecting system preferences. Never rely on color, vibration or animation alone. Provide at least 48 dp touch targets. Announce one meaningful outcome, suppress duplicate decorative semantics and preserve keyboard and screen reader focus.

**Performance.** Cache paths and static geometry in `drawWithCache`. Read per-frame values in draw or layer callbacks. Avoid allocating particle lists per frame. Cancel effects on disposal and when no longer visible. Compare frame timing before and after on the same device for scrolling, quick taps and result transitions. Confirm no idle redraw loop using inspection tools.

## Agent handoff

Choose a single recommendation and substitute its ID in this prompt. The HTML edition includes a prompt for each item.

> Implement only R03 from docs/UX_REVIEW.md. Read AGENTS.md, docs/DESIGN.md, the selected section, its linked code and the shared motion and verification guidance. Inspect current behavior first. Keep the proposal's intent if the branch has moved. Preserve privacy, API contracts, Circuit state flow and existing navigation. Use the simplest appropriate Compose API. Implement the change, test the acceptance cases and report any scope or behavior differences. Include before and after evidence where available. Leave all other recommendations untouched.

### Verification checklist

- **Logic.** Use lightweight fakes and Google Truth for presenter, collector and repository changes. Exercise success, partial success, failure, retry, stale results and cancellation where relevant. Keep API schemas, opt-in choices and byte limits intact.
- **Motion.** In Compose tests pause the test clock. Inspect the initial, overlapping and settled frames. Retest with animations disabled, fast repeated events, rotation, Back and process restoration. Confirm one event produces at most one acknowledgment.
- **Visuals.** Capture light and dark, narrow and expanded layouts, default and 200% font scale. Check system insets, RTL, TalkBack, long translations and contrast. Use synthetic data. Never capture live credentials, codes or personal records.
- **Delivery.** For a user-visible change update the Unreleased section in CHANGELOG.md. Run the repository checks below before committing implementation work. Include test results, any device checks still outstanding and the chosen recommendation ID in the handoff.

```bash
./gradlew formatKotlin
./gradlew assembleDebug testDebugUnitTest :core:model:test lintKotlin
```

### Evidence and limits

[All 22 light screens](../project-resources/screenshots/pixel-11-pro-2026.12.25-v0.3.0-light/) · [Dark screens](../project-resources/screenshots/pixel-11-pro-2026.12.25-v0.3.0-dark/) · [Paired dashboard in dark mode](../project-resources/screenshots/pixel-11-pro-2026.12.25-v0.3.0-dark/19_dashboard_synced.png) · [Pairing in dark mode](../project-resources/screenshots/pixel-11-pro-2026.12.25-v0.3.0-dark/06_pairing.png)

The concepts are independent design candidates. Confirm behavior, accessibility and timing on a device before treating any proposal as validated. To maintain these editions, update matching IDs in both files, keep diagrams in `docs/ux/` and recheck links after renames. Open the HTML inside the checkout for local fonts, screenshots and source links.
