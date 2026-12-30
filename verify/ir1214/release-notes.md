## What's new
- **Automatic in-app updates:** daily lightweight background checks and enabled-by-default APK downloads over unmetered networks only, with battery and storage safeguards and independent switches. Manual checks/downloads and local APK import remain available. Progress and cancellation, exact release size, SHA-256 when published, package ID, newer version and existing signing certificate are checked before the Android installer opens. No browser or silent installation is required.
- **Guided remote matching:** prioritize known model names, compare recorded command signals, and record button-by-button appliance responses. Only the user initiates each transmission; similarity is not proof of compatibility.
- **Custom controls for saved remotes:** per-device labels and ordered quick controls, including widget buttons. Existing shortcut IDs, device artwork and direct EdgeSwitch routes are retained.
- **Scenes:** review, edit, reorder and time commands; wait for transmission acknowledgement, choose an explicit foreground countdown, stop manually or leave the app to cancel remaining operations.

All 17,306 existing profiles and 725,110 recorded command encodings remain unchanged. Lily remains a capture-needed listing; no unsupported waveform is fabricated. Logik signal-family aliases remain trial profiles requiring physical confirmation.

## Verification and limitations
- Seven host WebView regression suites and controlled transfer tests passed; all catalog signals passed structural validation.
- The exact originally signed Android 16 APK upgraded from public 1.2.12 and retained real saved remote/scene IDs. Guided matching (including the no-emitter guard), per-device customization, scene editing, updater switches and persisted unmetered job constraints passed. The predecessor's native in-app APK import and Android confirmation also passed.
- An isolated Android 14 fixture executed the real production updater code with separately test-signed APKs and synthetic HTTPS release metadata: a corrupt digest was rejected; a good scheduled transfer produced a byte-identical validated cache and opened Android's native confirmation without automatic installation. This was not a live public future release.
- Supplemental exact Android 14 UI and focused same-version picker/navigation checks were not completed at release verification; one Android 16 test remained on the Guided screen instead of reaching the picker. The host version rejection and both WebView update routes from Guided passed. These narrower native checks are not claimed as passed.
- Actual household IR appliance response, Lily/Logik physical compatibility, Bluetooth/TV hardware and physical Redmi behavior still need device testing. IR requires a working transmitter and foreground line of sight; no unattended scene scheduling.

Verification: [signed Android upgrade and UI](https://github.com/tbzmike/PulseIR/actions/runs/52768653124) · [actual scheduled transfer fixture](https://github.com/tbzmike/PulseIR/actions/runs/52769207717) · [supplemental native checks](https://github.com/tbzmike/PulseIR/actions/runs/52769894489).

**APK SHA-256:** `513d2d7734b968500fe73385e452c7465eb9270baa5c24b5673be312f6ed4775`  
Download the APK under Assets. This release retains the original signing certificate. The app's source is not publicly distributed.
