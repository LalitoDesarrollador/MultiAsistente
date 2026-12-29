# English quick start

**Multi Assistant** turns a Wear OS watch into the microphone and speaker for **Gemini Live** and **Duet** (Claude's voice mode) running on your phone, and
adds **Private**, an assistant of its own that uses your Gemini API key.

It was built for one Samsung Galaxy S25 Ultra and one TicWatch Pro 5, and it works there. Nothing else has been tested. It is a personal, unofficial project, not
affiliated with Google, Anthropic, Samsung or Mobvoi. The rest of the documentation is in Spanish.

## You need

- A phone and a Wear OS watch, already paired, with Android 11 or later. The bridge to Gemini and Duet is written for Android 14 or later on the phone.
- A Windows 10 or 11 computer, to install and to pair the bridge once.
- For Gemini and Duet: their official apps on the phone, signed in, with the phone in English or Spanish.
- For Private: a [Gemini API key](https://aistudio.google.com/apikey).

## Install

**With an AI agent** that can use your computer (Claude, Codex, Gemini in Antigravity), which is what I recommend: ask it to read [AGENTS.md](../AGENTS.md) in this
repository and guide you through the installation.

**Without one,** use the guided installer on Windows 10 or 11. You do not need to know about computers:

1. Put the phone, the watch and the computer on the same Wi-Fi network, with no VPN. Leave the watch on its charger.
2. Download `Instalar-MultiAsistente-2.5.0.exe` from [Releases](https://github.com/LalitoDesarrollador/MultiAsistente/releases/latest) and open it. It includes both apps and ADB. If it opens in Spanish, click
   **English**. The files are under **Assets**; you do not need “Source code”.
3. The file is not signed, so Windows warns you. In “Windows protected your PC”, click **More info** and **Run anyway**. If Windows asks about **adb.exe**, allow it on
   private networks.
   If in doubt, ask an AI agent to review its code, in [`tools/instalador`](../tools/instalador).
4. Follow the window. The installer was tested on emulators and in parts, **not yet from start to finish on real devices**. At each step it tells you what to tap, waits for you and says when it is right: phone, watch, microphone, key, bridge.

<p align="center"><img src="imagenes/asistente-en.webp" width="760" alt="The installer on the “Your phone” step"></p>

**By hand,** if the installer does not work for you:

1. Download [Platform Tools](https://developer.android.com/tools/releases/platform-tools) and extract it. Put both APKs and `puente.ps1`, from Releases, in the
   `platform-tools` folder. If you had version 2.4.0 or your own build, uninstall it first. Click the folder's address bar, type `powershell` and press Enter.
2. **Phone:** tap **Build number** seven times (Settings › About phone, and **Software information** on a Samsung). In **Developer options** turn on **USB debugging**, plug in the
   cable and run the first command. Accept the prompt on the phone with **Always allow**, run it again until it says `device`, and then install. On a Samsung, **Auto Blocker** may
   have to be off. If you tried the installer before, turn the phone's Wireless debugging off.

   ```powershell
   .\adb devices
   .\adb -d install -r .\MultiAsistente-telefono-2.5.0.apk
   ```

3. **Watch:** connect it to the same Wi-Fi as the computer; many watches turn Wi-Fi off by themselves. Tap **Build number** seven times (Settings › System › About › Versions). In **Developer options** turn on **ADB debugging** and **Wireless debugging**, then tap **Pair new
   device**. Use the address and code shown there for `pair`, and the address on the previous screen, which ends in a different number, for the rest:

   ```powershell
   .\adb pair PAIRING_ADDRESS CODE
   .\adb connect OTHER_ADDRESS
   .\adb -s OTHER_ADDRESS install -r .\MultiAsistente-reloj-2.5.0.apk
   ```

4. Open the app on the watch, swipe to **Gemini**, tap it and allow the microphone. It then says the bridge is off, which is normal at this point.
5. For Gemini and Duet, with the phone plugged in, unlocked and on Wi-Fi, run this and accept the prompts on the phone, with **Always allow** (on the Wi-Fi prompt, only if the network is yours):

   ```powershell
   powershell -ExecutionPolicy Bypass -File .\puente.ps1 -Vincular
   ```

6. In Developer options turn on **Disable adb authorization timeout**, or Android forgets the pairing after 7 days.
7. For Private, create a [key](https://aistudio.google.com/apikey) and save it in the phone app: **Private › API key › Save on both**.

Afterwards turn **Wireless debugging off** on both. If you use the bridge, keep **USB debugging on** on the phone, or it turns off.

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
