# Configurable listening timeouts Implementation Plan

> **For agentic workers:** Implement task-by-task with test-first changes and verify the full Android CI workflow on the resulting commit.

**Goal:** Let the user choose a 15-second, 30-second, or voice-activity-based command capture limit, consistently for offline English recognition and Android Russian recognition.

**Architecture:** `ListeningMode` in the existing core package owns the maximum capture duration. `Settings` persists the selection, the Settings screen exposes localized choices, and `JarvisService` passes the selected duration to both recognizers. Existing endpoint/VAD early-stop behavior remains enabled; the selected duration is a hard safety cap, with a longer cap for VAD mode.

**Tech Stack:** Kotlin, Android Views/ViewBinding, SharedPreferences, Robolectric/JUnit, Gradle CI.

**Spec:** `docs/REBUILD_ARCHITECTURE.md` — Stage 2 (voice, VAD, 15/30-second timeouts).

## Global Constraints

- Work only on `fix/listening-modes`, branched from `jarvis-v2-rebuild`; do not change `master` or merge branches.
- Keep the Russian UI complete and do not reintroduce Hindi resources.
- Preserve the existing wake-word, echo-cancellation, endpoint detection, and follow-up behavior.
- Keep VAD as the default to preserve current automatic end-of-speech behavior.
- A selected duration is a hard maximum, not a promise to record the full interval; speech endpoint detection may finish earlier.
- Do not claim real-device verification from CI.

## Review Focus

- Unknown/corrupt stored mode falls back safely to VAD.
- The selected mode survives app restart.
- Both offline and Android speech recognizers stop at the configured maximum.
- Follow-up listening retains its existing short timeout.
- The Russian and default resource files contain matching keys.

---

### Task 1: Persist and expose listening mode

**Files:**
- Modify: `app/src/main/java/com/jarvis/assistant/core/AssistantCore.kt`
- Modify: `app/src/main/java/com/jarvis/assistant/Settings.kt`
- Modify: `app/src/main/java/com/jarvis/assistant/ui/SettingsFragment.kt`
- Modify: `app/src/main/res/layout/fragment_settings.xml`
- Modify: `app/src/main/res/values/strings.xml`
- Modify: `app/src/main/res/values-ru/strings.xml`
- Test: `app/src/test/java/com/jarvis/assistant/SettingsPrivacyDefaultsTest.kt`

- [ ] Add failing tests for default VAD, persisted selections, and the 15/30/VAD duration policy.
- [ ] Run Android unit tests and confirm the new tests fail because the setting/policy is absent.
- [ ] Add duration values to `ListeningMode`, and persist the selected enum name in `Settings`, safely defaulting unknown values to VAD.
- [ ] Add localized settings chips for 15 seconds, 30 seconds, and automatic voice activity detection.
- [ ] Run Android unit tests and lint.

### Task 2: Apply the timeout to both recognition paths

**Files:**
- Modify: `app/src/main/java/com/jarvis/assistant/voice/VoiceInput.kt`
- Modify: `app/src/main/java/com/jarvis/assistant/voice/CommandListener.kt`
- Modify: `app/src/main/java/com/jarvis/assistant/service/JarvisService.kt`

- [ ] Pass the selected maximum duration to the offline recognizer's command session.
- [ ] Add a cancellable main-thread timeout to Android SpeechRecognizer, with safe callback cleanup.
- [ ] Pass the selected duration from the service; preserve the existing shorter follow-up window.
- [ ] Run the complete CI workflow: APK build, unit tests, lint, secret scan, catalog validation, CodeQL, and dependency review.
- [ ] Review the final diff and report CI and device-validation status separately.
