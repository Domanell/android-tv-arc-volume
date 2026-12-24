# ARC Volume

When a soundbar or AV receiver is connected over HDMI ARC or eARC, some Android TVs (for example
TCL Google TVs) stop showing the volume level. You press the volume button and only see `+` and
`-` arrows, so you have to guess how loud it is.

ARC Volume fixes that. Every time you change the volume, it shows the soundbar's current level
as a number right under the TV's own volume panel, and hides it together with the panel.

**[Download the latest release](https://github.com/Domanell/android-tv-arc-volume/releases/latest)** (Android TV and Google TV, Android 11 or newer)

On the [ARC Volume website](https://domanell.github.io/android-tv-arc-volume/) you can try the volume
display and its appearance options in your browser, or ask a question without a GitHub account.

|                                   Without ARC Volume                                    |                                           With ARC Volume                                           |                                             With the optional volume bar                                             |
| :-------------------------------------------------------------------------------------: | :-------------------------------------------------------------------------------------------------: | :------------------------------------------------------------------------------------------------------------------: |
| <img src="docs/before.png" alt="TCL volume panel with only + and - arrows" width="200"> | <img src="docs/after.png" alt="TCL volume panel with the ARC Volume level 30 under it" width="200"> | <img src="docs/bar.png" alt="ARC Volume bar and the level 28, for a TV that hides its own volume panel" width="200"> |

## What it does

- Shows the volume level of your soundbar or AV receiver as a number as soon as you press the
  remote, and a crossed-out speaker when the sound is muted.
- Detects by itself how many levels your soundbar moves per press (for example 2 on a Sony
  HT-S350), so the number is right without any setup.
- Has a 0.5 step for receivers that move the volume by half a level, and a mode that shows only
  the levels the receiver reports, for receivers whose volume jumps during rapid presses.
- Can show a volume bar next to the number, for TVs that show no volume panel at all while a
  soundbar is connected. It is off by default.
- Also shows the level when you change the volume with the receiver's own remote or from another
  HDMI device, such as an Android box, even if the TV itself shows nothing. The TV only has to pass
  the new level on to Android.
- Lets you set the place, size, colors and shape of the number and the bar, and how long they
  stay on screen, in [Appearance](#appearance).
- Shows the current volume level when you turn on the TV (depends on the TV).
- Has a [debug log](#debug-log) that helps find out why the number is wrong or missing on your TV.
- Has no ads, no accounts and no tracking. It goes online only when you check for updates. It is
  free and open source.

## Installation

ARC Volume needs Android 11 or newer. Android 11, 12 and 13 were tested in Android TV emulators;
HDMI ARC was tested on a TCL 55C7K running Android 14 with a Sony HT-S350 soundbar.

1. Download `arc-volume-<version>.apk` from the
   [latest release](https://github.com/Domanell/android-tv-arc-volume/releases/latest).
2. Copy it to the TV and install it. For example:
    - put it on a USB stick and open it with a file manager app on the TV;
    - use an app such as **Downloader** or **Send Files to TV**.

    The TV asks you to allow installing apps from that source; allow it.

3. Open **ARC Volume** from the TV's app list.
4. A message asks you to allow **Display over other apps**. Select **Allow**. The TV opens a list
   of apps; find **ARC Volume** in it, press OK to turn it on, then press Back.
5. The app's screen now says **Running**. Press Back to close it. ARC Volume keeps working in the
   background.

Change the volume to see the number.

To update later, open **About** and select **Check for updates**, or install the new APK over the
old one. Your settings are kept.

Some TVs, TCL among them, do not let apps start by themselves after a restart. Check this once in
[Starting with the TV](#starting-with-the-tv).

## Settings

Open **ARC Volume** from the app list.

### Appearance

Change the place, size, colors and shape of the number and the volume bar, and how long they stay
on screen. To move one, select its **Position**, move it with the arrows (hold an arrow to move
faster) and press OK. You can press the volume buttons here to compare with the TV's own panel.

The volume bar is off by default. Turn on **Show volume bar** if your TV shows no volume panel of
its own, or does not react when you change the volume from the receiver or another HDMI device. If
the bar never fills because your soundbar stops at a lower number, such as 30 or 50, turn off
**Automatic maximum** and set **Maximum level** to that number.

<img src="docs/bar-styles.png" alt="Volume bar styles: solid, segmented with the green to red gradient, outline, rounded segments, no track, and two horizontal bars" width="564">

### Volume tracking

**Tracking mode** sets how the number follows the volume. **Automatic step** is the default: ARC
Volume learns how many levels your soundbar moves per press, shows the new number right away, and
corrects it when the soundbar reports its real level. If the number keeps being wrong, select
**Measure step now** and follow the instructions on screen, or choose **Manual step** and set
**Step per press** yourself.

If your receiver moves by half a level per press, choose **Manual step** and set **Step per press**
to 0.5 (experimental). The receiver reports only whole numbers, so ARC Volume counts the halves
from your presses on the TV remote. With the receiver's own remote the number moves in whole steps.

If the number jumps back and forth when you press quickly, choose **Reported volume**. It shows
only the levels the receiver reports, without predicting the next one, so the number can be a
little late. Presses that the receiver does not report are not shown.

The 0.5 step and **Reported volume** need a TV that tells apps where a volume change came from, as
TCL TVs do. On other TVs the 0.5 step shows only whole numbers, and **Reported volume** shows no
number.

If your receiver's top volume is not 100 and the number differs from its display, turn on
**Receiver scale** and set **Receiver maximum** to the highest number the receiver can show, for
example 74. If the numbers already match, leave it off. It is not available with the 0.5 step.

### Permissions and auto-start

This screen shows whether ARC Volume may display over other apps and whether it started by itself
after the last TV restart. See [Starting with the TV](#starting-with-the-tv).

## Starting with the TV

If the number is missing after a TV restart, the TV did not start ARC Volume. To check, open
**ARC Volume > Permissions and auto-start** after a TV restart. If it says the app started by
itself, you are done. If not, the TV blocks apps from starting on their own. You can keep
opening the app once after each restart, or allow it to start by itself:

### TCL TVs: auto-start in TCL Guard

TCL TVs come with **TCL Guard** (also called Safety Guard), which decides which apps may start
with the TV.

1. In ARC Volume, open **Permissions and auto-start** and select **Auto-start**.
2. TCL Guard opens on **Permission Shield > Auto Launch**. Turn on **ARC Volume**.

Some TCL firmware hides the Auto Launch tab; ARC Volume tells you when that is the case. Then
allow auto-start with ADB, as described below. If TCL Guard is disabled on your TV, enable it in
**Settings > Apps** first.

### TCL TVs: auto-start with ADB

If TCL Guard has no Auto Launch tab, you can allow auto-start once from a computer with
[ADB](https://developer.android.com/tools/releases/platform-tools). The TV keeps this setting
after restarts.

1. On the TV, turn on developer options: open **Settings > System > About** and select
   **Android TV OS build** seven times.
2. Open **Settings > System > Developer options > Wireless debugging**, turn it on and choose
   **Pair device with pairing code**.
3. On the computer, run the three commands below with the values shown on the TV:
    - the pairing window shows the IP address with the **pairing port** and the **pairing code**;
    - the **Wireless debugging** screen itself shows the IP address with the **connect port**.
      The two ports are different.

    ```sh
    adb pair <tv-ip>:<pairing-port> <code>
    adb connect <tv-ip>:<connect-port>
    adb shell cmd appops set io.github.domanell.arcvolume AUTO_START allow
    ```

    For example, if the TV shows `192.168.0.14:37045` with code `482913` in the pairing window
    and `192.168.0.14:40103` on the Wireless debugging screen:

    ```sh
    adb pair 192.168.0.14:37045 482913
    adb connect 192.168.0.14:40103
    adb shell cmd appops set io.github.domanell.arcvolume AUTO_START allow
    ```

4. Restart the TV and check that the number appears without opening the app. You can turn
   wireless debugging off again.

To undo it, run the last command with `default` instead of `allow`, or uninstall the app.

## Troubleshooting

- **No number at all:** open ARC Volume. If it asks for **Display over other apps**, allow it.
  The screen should say **Running**. If you chose **Reported volume** in **Volume tracking**, switch
  back to **Automatic step**: that mode does not work on every TV.
- **The number is gone after a TV restart:** open ARC Volume once, or set up
  [Starting with the TV](#starting-with-the-tv).
- **The number disappears without a TV restart:** the TV stopped ARC Volume to free memory; open
  it once.
- **The number is wrong for a moment, then corrects itself:** this is normal for the first couple
  of single presses, while ARC Volume learns how far your soundbar moves per press. If it keeps
  happening, run **Volume tracking > Measure step now**.
- **The number is wrong right after the TV turns on:** this can happen if you changed the volume on
  the soundbar while the TV was off. Press a volume button once to correct it.
- **The number differs from the one on the receiver's display:** the receiver's top volume is
  probably not 100. In **Volume tracking**, turn on **Receiver scale** and set **Receiver maximum**
  to the highest number the receiver can show.
- **The number or the bar is in the wrong place on your TV:** move it with **Position** in
  **Appearance**.
- **The volume bar never fills:** your soundbar's top volume is lower than the TV's. In
  **Appearance**, turn off **Automatic maximum** and set **Maximum level** to the highest number
  your soundbar shows.
- **The number lags when you press quickly many times:** the soundbar itself reports its level
  late during fast presses; the number always ends on the right level.
- **The number jumps back and forth when you press quickly:** some receivers speed up the volume
  during quick presses, so the prediction is off. In **Volume tracking**, set **Tracking mode** to
  **Reported volume**.
- **Nothing shows at volume 0 or at the maximum:** the level does not change there, so the TV
  reports nothing.
- **The number is wrong in a way not listed here:** report it with the [Debug log](#debug-log).

## Debug log

If the number is wrong or missing and the steps in [Troubleshooting](#troubleshooting) do not
help, open **ARC Volume > Debug log** and repeat the problem with the volume buttons. Then send the
log in one of two ways:

- Select **Share log** and scan the QR code with your phone. The page that opens shows the log and
  helps you send it.
- Take a photo of the log or of the QR code and attach it to a
  [report](https://github.com/Domanell/android-tv-arc-volume/issues/new?template=tv-report.yml).

The log is recorded only while this screen is open, and nothing is sent until you send it yourself.

## How it works

The TV sends volume button presses to the soundbar or receiver over HDMI-CEC, and the device
reports its volume level back. This works the same over HDMI ARC and eARC. Android keeps the level,
but some TVs do not show it in their own volume panel. ARC Volume reads the level and shows it in a
small overlay on the screen.

The soundbar's report arrives about 300 ms after a press. Until then ARC Volume shows a prediction
based on the soundbar's step, or the last reported level in the **Reported volume** mode.

## Building from source

Requirements: JDK 17+, Android SDK with `build-tools;34.0.0` and `platforms;android-34`, and
bash (Git Bash on Windows). No Gradle.

```sh
bash build.sh            # version from the VERSION file
bash build.sh 1.2.3      # explicit version
bash test.sh             # only the tests; build.sh runs them before each build
```

The APK is written to `build/arc-volume-<version>.apk` and signed with a local debug key. For a
release key, set `ARC_KEYSTORE`, `ARC_KEYSTORE_PASS` and optionally `ARC_KEY_ALIAS`.

Release APKs are signed with:

```
CN=Oleksandr Pavlii
SHA-256 7c:67:13:97:79:fe:57:1c:9c:1e:9b:90:7a:3d:05:32:6c:69:5d:81:42:34:80:67:34:87:10:d0:66:41:f8:bc
```

## Support the developer

If you find ARC Volume useful, you can [support its development on Ko-fi](https://ko-fi.com/domanell).

[<img src="https://storage.ko-fi.com/cdn/kofi2.png" width="220" alt="Support me on Ko-fi">](https://ko-fi.com/domanell)

## License

MIT, see [LICENSE](LICENSE).
