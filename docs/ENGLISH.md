# English quick start

**Multi Assistant** turns a Wear OS watch into the microphone and speaker for **Gemini Live** and **Duet** (Claude's voice mode) running on your phone, and
adds **Private**, an assistant of its own that uses your Gemini API key.

It was built for one Samsung Galaxy S25 and one TicWatch Pro 5, and it works there. Nothing else has been tested. It is a personal, unofficial project, not
affiliated with Google, Anthropic, Samsung or Mobvoi. The rest of the documentation is in Spanish.

## You need

- A phone and a Wear OS watch, already paired, with Android 11 or later. The bridge to Gemini and Duet is written for Android 14 or later on the phone.
- A Windows computer with [ADB](https://developer.android.com/tools/releases/platform-tools), to install and to pair the bridge once.
- For Gemini and Duet: their official apps on the phone, signed in, with the phone in English or Spanish.
- For Private: a [Gemini API key](https://aistudio.google.com/apikey).

## Install

1. Download both APKs, same version, from [Releases](https://github.com/LalitoDesarrollador/GeminiAssistant/releases): `MultiAsistente-telefono` goes on the
   phone and `MultiAsistente-reloj` on the watch. If you had version 2.4.0 or your own build, uninstall it first.
2. Install them with `adb -s DEVICE_ID install -r FILE.apk`. The watch connects over Wi-Fi: turn on Wireless debugging and use `adb pair` and `adb connect`.
3. Open the app on both and allow the microphone on the watch.
4. With the phone plugged in and USB debugging on, pair the bridge using the script in this repository:

   ```powershell
   powershell -ExecutionPolicy Bypass -File tools\puente.ps1 -Vincular
   ```

   Keep USB debugging on afterwards. Android forgets the pairing after 7 days unless you turn on **Disable adb authorization timeout** in Developer options.
5. For Private, save your key in the phone app: **Private › API key**.

**Before pairing:** a paired app can do on your phone what an ADB-authorized computer can. That is what makes the bridge work without root, and it is a very
broad permission. Private works without it.

## Language

The app starts in your system's language: Spanish if the system is in Spanish, English otherwise. Change it on the phone (**Home**, at the bottom) or in the
watch settings, under «Idioma · Language». Both devices share it. The app's name in the launcher follows the system language.

## Use

Swipe between three faces: **Gemini**, **Private** and **Duet**. Tap to start. During a call, tap to mute or to interrupt; **✕** hangs up and leaves. The phone
must be unlocked to start a call.

## What you can ask Private

These are resolved on the watch, without asking the model. Anything else goes to Gemini, which can use the same tools.

- “Set a timer for fifteen minutes” · “Set an alarm for 7:30 am” · “Wake me up at half past seven” · “Show my alarms”
- “What time is it?” · “How much battery do I have?”
- “Open WhatsApp on my phone” · “Open Bluetooth settings”
- “Call Ana on my phone” · “Text Ana that I'm on my way”
- “Pause” · “Next song” · “Set the volume to 40% on my phone” · “Play the playlist Favorites”
- “Take me to Central Park” · “Find coffee shops on Maps”
- “Clear the conversation” · “Close the assistant”

Say **“on my phone”** or **“on my watch”** to choose where. Calls and messages are only prepared: the last tap is yours. It has no weather, location or web
search. Google Home needs your own build, because Google authorizes it by signature.

## Good to know

- The English screens were checked on emulators and the commands with automated tests. Real English speech has not been tried in everyday use. If a command is misunderstood, open an Issue with the sentence.
- **Conversation logging is on by default** on the watch, to help find faults: text only, up to 48 KB, never sent anywhere unless you export it. Turn it off in
  the watch settings.
- License: [Apache 2.0](../LICENSE).
