# MyanmarAIStudio

Myanmar + English text-to-speech Android app using Nara Mini v1 ONNX voices. Each voice is downloaded once (about 181 MB); after that, speech is generated offline.

Features: 4 voices, speed control, playback, WAV export (24 kHz mono).

## Build
```bash
bash scripts/fetch-assets.sh   # required once, needs internet
gradle :app:assembleDebug
```
A local build needs the Android SDK. GitHub Actions runs both steps for you.

## Termux: push to GitHub
1. Extract this ZIP.
2. Move into the project directory.
3. Set Git identity if needed, then run:
```bash
git init
git branch -M main
git add .
git commit -m "Initial MyanmarAIStudio Android project"
git remote add origin https://github.com/moneydrop641-sudo/MyanmarAIStudio.git
git push -u origin main
```
If Git says `remote origin already exists`, use:
```bash
git remote set-url origin https://github.com/moneydrop641-sudo/MyanmarAIStudio.git
```
Use a GitHub Personal Access Token when Git asks for a password. A classic token needs the `repo` and `workflow` scopes (a fine-grained token needs Contents and Workflows write access), otherwise GitHub rejects the push because of `.github/workflows/`. Never put the token in this repository.

## Get the APK
Push to GitHub, open **Actions**, open the latest **Android Debug APK** run and download the `MyanmarAIStudio-debug` artifact.

## Credits
Uses Nara Mini v1 by Nara contributors (https://naraaudio.app), a Kokoro-based Burmese and English speech model. Engine code from amkyawdev/nara-voice-engine, Apache 2.0, modified for Android (see `third_party/nara/`). English pronunciations from CMUdict.
