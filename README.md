# ARC Volume

When a soundbar or AV receiver is connected over HDMI ARC or eARC, some Android TVs (for example
TCL Google TVs) stop showing the volume level. You press the volume button and only see `+` and
`-` arrows, so you have to guess how loud it is.

ARC Volume fixes that. Every time you change the volume, it shows the soundbar's current level
as a number right under the TV's own volume panel, and hides it together with the panel.

**[Download the latest release](https://github.com/Domanell/android-tv-arc-volume/releases/latest)** (Android TV and Google TV, Android 11 or newer)

You can also visit the [ARC Volume website](https://domanell.github.io/android-tv-arc-volume/) to see
how the app works and try its volume display and appearance options in your browser. You can download
the app there too, or ask a question without a GitHub account.

|                                   Without ARC Volume                                    |                                           With ARC Volume                                           |                                             With the optional volume bar                                             |
| :-------------------------------------------------------------------------------------: | :-------------------------------------------------------------------------------------------------: | :------------------------------------------------------------------------------------------------------------------: |
| <img src="docs/before.png" alt="TCL volume panel with only + and - arrows" width="200"> | <img src="docs/after.png" alt="TCL volume panel with the ARC Volume level 30 under it" width="200"> | <img src="docs/bar.png" alt="ARC Volume bar and the level 28, for a TV that hides its own volume panel" width="200"> |

## What it does

- Shows the soundbar's volume level as a number as soon as you press the remote, and a
  crossed-out speaker when the sound is muted.

- Detects by itself how many levels your soundbar moves per press (for example 2 on a Sony
  HT-S350), so the number is right without any setup.
- Has a 0.5 step for receivers that move the volume by half a level, and a mode that shows only
  the levels the receiver reports, for receivers whose volume jumps during rapid presses.
- Can show a volume bar next to the number. It is for TVs that show no volume panel at
  all while a soundbar is connected, and for volume changed from another device: the
  receiver's own remote, or another device on HDMI such as an Android box. Some TVs ignore
  those changes and show nothing; ARC Volume shows the number and the bar over whatever is on
  screen, as long as the TV passes the new level on to Android. It is off by default.
- Lets you set the place, size, colors and shape of the number and the bar, and how long they
  stay on screen, in [Appearance](#settings).
- Has a [debug log](#debug-log) screen to find out why the number is wrong on your TV.
- Has no ads, no accounts, no internet access and no tracking. It is free and open source.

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

Change the volume to see the number. To update later, install the new APK over the old one; your
settings are kept.

Some TVs, TCL among them, do not let apps start by themselves after a restart. Check this once in
[Starting with the TV](#starting-with-the-tv).

## Settings

Open **ARC Volume** from the app list.

- **Appearance:** changes the place, size, colors, shape and other details of the number and
  of the volume bar, and how long they stay on screen. To move one, select its **Position**,
  move it with the arrows (hold an arrow to move faster) and press OK. You can press the volume
  buttons here to compare with the TV's own panel.

    The volume bar is off by default. Turn on **Show volume bar** if your TV shows no volume
    panel of its own, or if you change the volume from the receiver or from another device on
    HDMI and the TV does not react. With the bar on, you can also set the volume level at which
    it is full. The top volume of some soundbars and receivers is not 100 but another number,
    such as 30 or 50. **Automatic maximum** takes it from the TV; if the bar still fills too
    early or never fills, turn it off and set **Maximum level** to the highest number your
    soundbar shows.

    <img src="docs/bar-styles.png" alt="Volume bar styles: solid, segmented with the green to red gradient, outline, rounded segments, no track, and two horizontal bars" width="564">

- **Volume tracking:** choose how the number follows the volume. **Automatic step** learns the
  soundbar's step and shows the new number right away. **Manual step** uses the step you set,
  including an experimental 0.5 step for receivers that move by half a level. **Reported volume**
  shows only the levels the receiver reports, without predicting the next one. See
  [How it works](#how-it-works) for details.

    This screen also has a tool that measures your soundbar's step: select **Measure step now** and
    follow the instructions on screen.

    Some receivers have a top volume other than 100, such as 74, and ARC Volume may then show a
    different number than the receiver's display. To make the numbers match, turn on
    **Receiver scale** and set **Receiver maximum** to the highest number the receiver can show.
    If the numbers match without it, leave it off.

- **Permissions and auto-start:** shows whether ARC Volume may display over other apps and
  whether it started by itself after the last TV restart.
- **About:** shows the app description, source code and an optional link and QR code to support development.
- **Debug log:** shows what the app sees, for troubleshooting. See [Debug log](#debug-log).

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

## How it works

The TV sends volume button presses to the soundbar over HDMI-CEC, and the soundbar reports its
level back. This is the same over ARC and eARC, because both use HDMI-CEC for the volume. Android
keeps that level, but in ARC "full volume" mode the TV's panel does not show it. The soundbar
also reports its level when you change the volume with its own remote or from another HDMI
device; if the TV passes that report on to Android, ARC Volume shows it too. ARC Volume reads the
level and draws it in a small overlay.

After a press, the TV first moves its own value by one, and the soundbar's real level arrives
about 300 ms later. What ARC Volume shows in between depends on the mode chosen in **Volume
tracking**.

- **Automatic step:** the default. ARC Volume learns how many levels the soundbar moves per press
  and uses it to predict the new level right away. When the real level arrives from the soundbar,
  ARC Volume shows it instead of the prediction.
- **Manual step:** works like Automatic step, but uses the step you set in **Step per press**
  instead of learning it. There are two kinds of step:
    - **1 or more:** the number of levels a soundbar or receiver moves per press. ARC Volume
      predicts the new level with it, and the real level replaces the prediction when it arrives.
      Use it when the automatic step is wrong or when you already know the step.
    - **0.5, experimental:** for receivers that move the volume by half a level per press. The
      receiver reports only whole numbers, so ARC Volume estimates the halves: each press on the TV
      remote moves the number by 0.5. With the receiver's own remote the number moves in whole
      steps. Needs a TV that marks remote presses (supported on TCL).
- **Reported volume:** shows only the last level the audio device reported, without using a step
  to predict the next value, so updates may be delayed. Use it if the predicted number jumps back
  and forth, for example when the receiver speeds up the volume during rapid presses. During rapid
  presses on the TV remote the number stays where it is and shows the final level once you stop.
  A press on the receiver's own remote is not shown if the receiver does not report it to the TV.
  This mode needs a TV that marks HDMI audio updates (supported on TCL); otherwise no number is
  shown.

## Troubleshooting

- **No number at all:** open ARC Volume. If it asks for **Display over other apps**, allow it.
  The screen should say **Running**.
- **The number is gone after a TV restart:** open ARC Volume once, or set up
  [Starting with the TV](#starting-with-the-tv).
- **The number disappears without a TV restart:** the TV stopped ARC Volume to free memory; open
  it once.
- **The number is wrong for a moment, then corrects itself:** this is normal for the first couple
  of single presses, while ARC Volume learns how far your soundbar moves per press. If it keeps
  happening, run **Volume tracking > Measure step now**.
- **The number differs from the one on the receiver's display:** this can happen when the
  receiver's top volume is not 100 but another number, such as 74. In that case, turn on
  **Receiver scale** in **Volume tracking** and set **Receiver maximum** to the highest number the
  receiver can show.
- **The number or the bar is in the wrong place on your TV:** move it with **Position** in
  **Appearance**.
- **The volume bar never fills, or fills too early:** the soundbar's top level differs from the
  TV's. In **Appearance**, turn off **Automatic maximum** and set **Maximum level** to the
  highest number your soundbar shows.
- **The number lags when you press quickly many times:** the soundbar itself reports its level
  late during fast presses; the number always ends on the right level.
- **Nothing shows at volume 0 or at the maximum:** the level does not change there, so the TV
  reports nothing.
- **The number is wrong in a way not listed here:** open [Debug log](#debug-log), press the volume
  buttons a few times and look at the Events page.

## Debug log

If the number is wrong or missing and the steps in [Troubleshooting](#troubleshooting) do not
help, open **ARC Volume > Debug log**. It shows what ARC Volume sees, so a problem can be found
without guessing. Use Left/Right on **Page** to switch pages:

- **Events:** every volume change the TV reports, newest first. `VOL 20>21` is the volume index
  before and after the change; `shown` is the number ARC Volume displays (with the 0.5 step it can
  be 20.5, with the receiver scale it is the converted number); `key=Y` marks a change that looks
  like a remote press; `FLAGS=4097` is the TV moving its own value, `FLAGS=256` is the soundbar's
  report arriving. `SETTLED` and `LEARNED` show when the step is confirmed or learned. Press
  Volume up a few times with the TV remote, then with the soundbar remote, and read the lines.
- **State:** app version, TV model and Android build, whether the service is running and how it
  was started last, the overlay permission, the auto-start check, the audio outputs, and the main
  HDMI-CEC settings.
- **CEC (TCL):** the HDMI-CEC messages between the TV and the soundbar, for example
  `S <User Control Pressed> 05:44 <Keycode type = Volume up>` and
  `R <Report Audio Status> 50:7A:14 = 20`. This page **works only on TCL TVs**, because only TCL
  firmware writes these messages to the system log. Android lets an app read that log only after
  a permission is granted with ADB, so the page shows the command until then:

    ```sh
    adb shell pm grant io.github.domanell.arcvolume android.permission.READ_LOGS
    ```

    The first time you open the page, Android asks whether ARC Volume may access all device logs;
    **Allow one-time access** is enough. To take the permission back, run the same command with
    `pm revoke`.

Nothing is recorded or read while the Debug log screen is closed. The events stay in memory only
while the screen is open and are never saved or sent anywhere. To report a problem, take a photo
of the Events and State pages (and CEC, if you granted the permission) after pressing the volume
buttons a few times.

## Building from source

Requirements: JDK 17+, Android SDK with `build-tools;34.0.0` and `platforms;android-34`, and
bash (Git Bash on Windows). No Gradle.

```sh
bash build.sh            # version from the VERSION file
bash build.sh 1.2.3      # explicit version
bash build.sh 1.4.0-beta.1   # test build of the coming 1.4.0 (beta 1 to 9, only for x.y.0)
```

A beta build has a version code just below the final release, so it updates the last release
and the final release updates it.

The APK is written to `build/arc-volume-<version>.apk` and signed with a local debug key. For a
release key, set `ARC_KEYSTORE`, `ARC_KEYSTORE_PASS` and optionally `ARC_KEY_ALIAS`.

Release APKs are signed with:

```
CN=Oleksandr Pavlii
SHA-256 7c:67:13:97:79:fe:57:1c:9c:1e:9b:90:7a:3d:05:32:6c:69:5d:81:42:34:80:67:34:87:10:d0:66:41:f8:bc
```

Logs: `adb logcat -s ArcVolume`. To log every volume event too, run
`adb shell setprop log.tag.ArcVolume DEBUG` first.

## Support the developer

If you find ARC Volume useful, you can [support its development on Ko-fi](https://ko-fi.com/domanell).

[<img src="https://storage.ko-fi.com/cdn/kofi2.png" width="220" alt="Support me on Ko-fi">](https://ko-fi.com/domanell)

## License

MIT, see [LICENSE](LICENSE).
