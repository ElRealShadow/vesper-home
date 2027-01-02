# Vesper Home · Help, setup & privacy

Setup options, troubleshooting, privacy details and credits for Vesper Home 1.10.2. Back to the [README](../README.md), or see [Features & Live TV](features.md) and [Build & tools](build-and-tools.md).

## First steps on the TV

[Install](../README.md#install) has the short version. This is the rest of it.

- **The setup:** On its first screen, pick **Set up Vesper**. It asks one question at a time: first your TMDB key (scan the QR code with your phone, or type it), and which app plays your films if you have more than one. Then Vesper is ready. If you like, it goes on with [the apps you already use](features.md#your-apps) and the Home button. You can skip most questions, and **Back** goes to the one before.
- **Settings → Setup** shows how each of these is now. **OK** on a line asks that one question again. For the Home button you can also go straight to **Settings → Device & remote → Home screen & button**.
- **The first screen:** Without a TMDB key there are no film pictures yet, so Vesper greets you with **Set up Vesper** on its own starry sky. It goes once there's a key, or when films arrive another way, like from an add-on. Don't want it? Switch on **Hide this on Home**, at the bottom of **Settings → Setup**. That switch is only there while there's no key.
- **The TMDB key, three ways:** Scan the QR code with a phone on the same Wi-Fi, press **Type TMDB key on TV**, or [set it up from a computer](#install-from-a-computer).
- **The phone page:** Playlists, add-ons, Nuvio collections, wallpapers, avatars and backups go through your phone. Open **Settings → Backup & updates → Phone setup & backup (QR)** and scan the code with a phone on the same Wi-Fi.

## Install from a computer

Most people install Vesper right on the TV with Downloader code **`4975548`** (see [Install](../README.md#install)). If you prefer ADB from a PC or Mac, use the scripts below. On Android 13+, you don't need a computer to unlock the restricted **Vesper Home button** Accessibility service anymore: [unlock it with your phone](#unlock-the-home-button-with-your-phone).

<details>
<summary><b>From a Mac (ADB toolkit)</b></summary>

<br>

Enable **Network debugging** on the Shield first: *Settings → Device Preferences → About*, click *Build* 7 times, then *Developer options → Network debugging*.

1. Install ADB (no JDK or Android SDK needed):
   ```bash
   brew install --cask android-platform-tools
   ```
2. Download `VesperHome.apk` from [the latest release](https://github.com/KC900/vesper-home/releases/latest) into `tools/windows/` (or the repo root).
3. Save your TV's IP and keys in `~/.config/vesper-kit/config.env` (outside the repo):
   ```bash
   mkdir -p ~/.config/vesper-kit
   cat <<'EOF' > ~/.config/vesper-kit/config.env
   IP=192.168.1.50:5555
   TMDB_KEY=your_tmdb_api_key
   # Optional:
   # LIVETV=https://your-livetv-worker.workers.dev
   # NEXTDNS_ID=your_profile_id
   # NEXTDNS_KEY=your_nextdns_api_key   (only for the blocking stats in tools/mac/health-check.command)
   EOF
   ```
   Already have `tools/windows/config.bat`? Run `tools/mac/migrate-config-local.command` to copy it over.
4. Run `tools/mac/install-vesper.command`. It backs up your current Home and accessibility settings, installs the APK, pushes your keys over local ADB, sets Vesper as Home, and enables its Home-button service (keeping any other accessibility services enabled).

To build from source instead, run `tools/mac/build-and-install.command` (see [Build & test](build-and-tools.md#build-and-test)).

</details>

<details>
<summary><b>From Windows</b></summary>

<br>

These scripts come from the original kit and haven't been tested since the rename; please open an issue if anything breaks.

1. Download `VesperHome.apk` from [the latest release](https://github.com/KC900/vesper-home/releases/latest) into `tools/windows/`.
2. Run `tools/windows/get-adb.bat`, then `tools/windows/find-projector.bat` (or `tools/windows/pair-device.bat` for Wireless debugging on Android 11+).
3. Run `tools/windows/setup-config.bat` to save your TV's IP and keys in `tools/windows/config.bat` (ignored by git).
4. Run `tools/windows/install-vesper.bat`.

</details>

The install scripts send keys directly from your computer to your TV over local ADB, and Vesper only uses each one with its own service: the TMDB key with TMDB, the NextDNS profile ID for Private DNS, and your Live TV worker for Live TV. The optional NextDNS API key is only read by the health check on your computer; Vesper on the TV doesn't use it.

## Updating and going back

- **v1.9.4+:** With **Check for updates** on (**Settings → Backup & updates**), Vesper checks GitHub every six hours (again after an hour if GitHub doesn't answer). A new version shows as a small pill at the top right of Home, next to Search. Press **OK** on it and pick **Later**, and it's gone until the version after, or **Install now** to download and install (Android asks you to confirm, and on the first time asks to allow **Install unknown apps** for Vesper Home).
- **Manual updates (v1.4.0+):** Open **Settings → Backup & updates → About & updates → Install now**.
- **On v1.3.3:** Open **Settings → Device & Live TV → About → Install now**.
- **Earlier versions (or any version):** Enter **`4975548`** in Downloader and install. Your settings stay intact either way.
- **Returning to your original launcher:** On Google TV or Android TV with Google's launcher, open **Settings → Device & remote → Uninstall Vesper**. Vesper verifies Google Home is re-enabled before opening Android's uninstall screen (if that check fails, follow the on-screen recovery prompt; Network debugging may be needed if Google Home is still disabled). On Fire TV, use **Settings → Device & remote → Uninstall Vesper** or uninstall from the TV's app settings as usual. On other TVs without Google's launcher, make sure another launcher is active first, then uninstall normally. From a computer, you can also run `tools/mac/use-original-home.command` or `tools/windows/use-original-home.bat` (or `uninstall-vesper`).

## Privacy

No Vesper account, no analytics, no crash reporting. Every network request Vesper makes (or triggers via Android) is listed here:

| Service | When | Purpose |
|---|---|---|
| **TMDB** (your own key) | Always | Artwork, logos, details, search, and service rows (**See all** asks for more titles as you scroll down). Continue watching titles are also looked up for artwork, sorting, and "Because you watched…" picks. With Nuvio Connect, Simkl or MDBList, the series you watched are looked up once a day at most, to see if a new season is out, and suggestions now and then, to see if you know them already. A title from your Watchlist or an add-on's list whose picture comes from somewhere else is looked up by its number when you rest on it, for a sharp picture without text. |
| Third-party fallback catalogue | Only without a TMDB key, or if TMDB returns no rows | Streaming service rows |
| **Nuvio** (api.nuvio.tv) | Only while **Nuvio Connect** is on (**Settings → Apps & Live TV → Connections**): when you sign in, when Home comes up (at most once a minute, and once more if Nuvio didn't answer), while Home stays on screen (every ten seconds whether you watched something, once a minute whether your shared Watchlist changed, and everything once in five minutes; only every 15 minutes once nobody has pressed a button for four hours), when you come back from Nuvio or switch people, and when you open its page in Settings or in the setup | Signing in, the names of your Nuvio profiles, which add-ons you have there (only for the setup's page about your lists), and what each linked profile watched (the last two months, and once a week the last three years). Only for someone who said yes to **One Watchlist with Nuvio**: what's saved in their library there, and what they save or remove in Vesper, also right when they do (its name, year, whether it's a film or a series, IMDb or TMDB number, a link to TMDB's poster and when they saved it, with a random number so Vesper knows its own changes again). Otherwise Vesper only reads |
| **Simkl** (api.simkl.com) | Only for someone who connected it (**Settings → Apps & Live TV → Connections → Simkl**): when they connect or disconnect, when Home comes up or you press a button there (at most once every 15 minutes, or after a minute if Simkl didn't answer), when they come back from their player, at a switch to them, and right after Nuvio is connected or someone's link to it changes | Signing in, and what that person stopped halfway and is watching. Vesper says which app and version it is. It only reads |
| **MDBList** (api.mdblist.com) | Only for someone who connected it (**Settings → Apps & Live TV → Connections → MDBList**): at the same moments as Simkl, but at most once every two minutes, and also while Home just stays on screen (every 15 minutes once nobody has pressed a button for four hours, or when the account has few questions left for the day) | Signing in, what that person paused, and what's next for them. MDBList has one kind of permission, for everything in the account. Vesper only reads |
| **Open-Meteo**; **ipapi.co**, **geojs.io**, **ipwho.is** | While Weather is enabled. IP lookups are skipped once you set a city (**Settings → Home & ambient → Clock & weather → Weather location**). | Forecast and location |
| Android speech recognition | When using voice search | Your TV's speech provider (Google on Shield) may send audio to its servers |
| GitHub and Wikimedia | Showing service tiles | Service logos and artwork |
| Metahub (Stremio's public pictures) | When a title has no wide picture of its own, mostly from an add-on list or your Watchlist | A wide picture for the background. The link holds only the title's IMDb id. Also the posters behind a folder of a Nuvio collection that has no picture of its own, when you rest on it the first time: thirty films at most |
| Picture sites that your player apps, add-ons, Nuvio collections, channel lists or the fallback catalogue link to (IMDb's or TheTVDB's, for example) | When Vesper shows one of their titles or channels, or is about to; also from your Watchlist | Posters, backgrounds and logos. The app, add-on, collections file or list supplies the link, which can include a key you set there (for rating posters or your own media server, for example). For a YouTube video, Vesper asks YouTube for the larger version of the same picture |
| Your YouTube app (YouTube, SmartTube, TizenTube Cobalt…) | When opening a trailer | Playing the trailer |
| GitHub Releases API | Every six hours while **Check for updates** is on (**Settings → Backup & updates**), again after an hour if GitHub doesn't answer, or when opening **About & updates** | Checking for newer versions and downloading the verified APK on **Install now** |
| GitHub (public Live TV lists & guide data) | While **Live TV** is on Home and opens Vesper's own guide: when Home starts, and now and then while you use it. Also when you open the TV guide or preview public channels | Free public channels and EPG, and what's on now |
| Each free channel's own stream and logo servers | When you watch or preview a public channel | Playing the channel |
| Your Live TV worker | Only if configured | Self-hosted public channels and EPG |
| **NextDNS** | Only while **Ad & tracker blocking** is on | Android sends the TV's DNS lookups to your NextDNS profile (Private DNS). Vesper itself doesn't contact NextDNS. |
| Your playlists (up to three) and their guide URLs | Only if added: daily, 30 min after a failed download, and on **Reload now**; streams/logos when watching or previewing | Your IPTV channels |
| Your add-ons | The ones you have in Nuvio: once, for the setup's page about your lists, what lists they have. Vesper keeps only the add-ons you pick a list of. The rest only if added: manifest daily, Watchlist/Spotlight lists ~every 30 min while Home is open (~5 min after failure) and on reload, more titles of a list as you scroll down in **See all**, the lists in a Nuvio collection's folder when you open it, or (three at most) when you rest on it on Home and its films aren't on the TV yet, channel lists when opened in the guide, EPG for focused channels, streams when watching | Channels, EPG, and lists |

- **Vesper Home button** (Accessibility service) listens for remote keys to handle Home and your remapped buttons, and can open recent apps or sleep the TV when triggered by you or a timer/Bedtime. While it's on, some TVs move the volume only one step when you hold **Volume**. Where Android lets it see that button, it steps the volume for you while you hold it, and leaves one line per press in the TV's own log (how far the volume moved, and why it stopped). Where Android doesn't, holding still moves one step. For that, **Settings → Device & remote → Home screen & button** has **Fix for holding Volume** (off until you turn it on, not on Shield or a Fire TV with an HDMI input of its own). It worked with the remote of a Hisense TV with Google TV ([#5](https://github.com/KC900/vesper-home/issues/5)); with that of our Fire TV Stick 4K Max it made no difference. With it on, Vesper leaves every button to the TV. Home still opens Vesper, but the TV's own home screen can show for a moment, and does each time you press Home twice quickly. You lose holding Home for **All apps**, pressing Home twice for recent apps, and the jobs you gave under **Remote buttons**. Holding Home then does what the TV itself does with it: on a Chromecast, it opens Google's quick settings, and Home or Back there takes you to Vesper. On a Fire TV you only lose the jobs, and going back from one of Amazon's own pages to its home screen opens Vesper. It can't read the screen, and nothing leaves the TV.
- **VPN at the top** only asks Android whether a VPN is on, yes or no. Vesper doesn't learn which one, needs no extra permission for it, and sends nothing. A VPN on your router doesn't show.
- **Song at the top** and Ambient's **Album cover** (both off until you pick them under **Settings → Home & ambient → Music**) need Android's **Notification access**. Vesper asks, then switches it on for itself over the TV's own debugging, as it does **Usage access**. Where that doesn't work (Google TV on Android 13 and later, or with debugging off), or the prompt isn't allowed, it opens the TV's own **Notification access** page so you can allow it there; until then the song stays off. If the TV calls it a restricted setting, setting up the Home button (with Phone setup or the computer script) may unlock it. A Fire TV doesn't let Vesper switch it on. The access covers notifications too, but Vesper reads none of them: it only looks at what your music app is playing (song, artist and the cover the app shares) to show it on screen. It doesn't fetch covers from web links, skips sessions that say they're video, saves no playback details and sends nothing. **Pause**, **Play** and **Next song** in the menu on the clock go to the music app itself, and only when you press them. Turning the song off in Vesper leaves the access on; take it back on the TV's **Notification access** page.
- **Continue watching** reads from Android's local Watch Next provider on the TV (populated by Nuvio, VesperTV, Jellyfin apps, etc.). Stremio keeps a row of its own there, and Vesper reads only that one: **Continue Watching**, not its library. Because that row has no times, Vesper notes on this TV when it saw a title change, by the title's number. Those notes aren't in a backup, and they're gone when you switch Stremio off under **Apps that fill in**, or remove it. With more people in Vesper, everyone's last row and who opened Nuvio last are kept on this TV too, not in a backup.
- **For you** notes on this TV which suggestions were on screen, and on how many days, so one you keep passing by can go away for a while. It's by number, for each person apart, never in a backup, and nothing leaves the TV.
- **Where your titles come from** and **the last 40 events** in a bug report are kept on this TV only, never in a backup: which app last had something for Continue watching and when, without titles, and fixed sentences such as "Home pressed", without the names of other apps. On Android 11 and newer the report also says when Android stopped Vesper, and why.
- **Nuvio Connect** sends your email and password to Nuvio once, to sign in. Vesper keeps no password: it keeps the pass Nuvio gives back, with your email address, encrypted with a key that never leaves the TV. The links between people and the last lists it read, with what they watched in the last three years, are on the TV too. None of it is in a backup, a log or the details for a bug report. Titles you save, hide or open in Vesper yourself are kept as any other title, and those do go along in your backup. With **One Watchlist with Nuvio** a copy of what's in your library there is on the TV too, and not in a backup. **Disconnect** deletes all of it from the TV; nothing changes in Nuvio. When nobody is linked any more, the sign-in stays until you press **Disconnect**.
- **Signing in to Nuvio on your phone** uses a page on the TV itself, with its own random address, that can do nothing else. It's there while the QR code is on the TV, and stops when you've signed in, close it or leave that screen. Your phone locks what you type with a key from the QR code that it never sends, so someone listening in on your Wi-Fi can't read it. Someone who runs that Wi-Fi and changes pages on their way could: on a network you don't trust, pick **Type it here**. Your phone may call the page "not secure", because it comes straight from the TV and not from a website.
- **Simkl:** you say yes on your phone, so Vesper never sees your password. It keeps the pass Simkl gives back, one for each person who connected, encrypted with a key that never leaves the TV. What it last read is on the TV too. None of it is in a backup, a log or the details for a bug report. **Disconnect** deletes it from the TV and tells Simkl to end the sign-in. So does deleting that person, switching people off or putting back a backup. Nothing else changes in your account there.
- **MDBList** works like Simkl: a yes on your phone, a pass that's encrypted on the TV, and all of it gone with **Disconnect**. One thing differs. MDBList has only one kind of permission, for everything in your account, so your phone may ask for more than Vesper uses: Vesper reads what you paused and what's next, and changes nothing. Connecting one of the two ends the other one's sign-in for you.
- **Today's games**, if you switch it on, reads the row VesperTV shares with the TV itself. Vesper looks nothing up about a game.
- **Phone setup** runs a temporary local web server on your Wi-Fi only while the QR dialog is open, protected by a fresh random token and shut down when you press Done. Your phone talks only to the TV; the TV then validates keys/cities/add-ons directly with their services. Backups and restores transfer directly between phone and TV. It's an ordinary http page: someone who can read the traffic on your Wi-Fi could use it too while the code is up, so don't open it on a network you don't trust.
- **Type on your phone** (**Phone** in Search) works the same way: a page on the TV itself, with its own random address. It only starts when you press the button. It stays up while you're in Search, also while you look at a title's Details from there, and stops when you leave Search, when Settings or another app comes in front, or after ten minutes without your phone. It can only search and open titles; keys, backups and settings aren't on it.
- **Recently opened** is kept on the TV, per profile, and goes along in your backup.
- **Backups & secrets:** TMDB keys, NextDNS IDs and keys, playlist and guide links, add-on links and Nuvio collections (a picture's link can hold a key) stay out of backups unless you explicitly opt in (and can be encrypted with an AES-256 passphrase). Your own Live TV address (the one under **Advanced** on the phone page) is always in the backup as plain text, also with a passphrase, so keep passwords out of it. Wallpapers and the TV-only **Hide this on Home** switch aren't backed up.

<a id="unlock-the-home-button-with-your-phone"></a>

## Unlock the Home button with your phone

On Android 13+, Android restricts the sideloaded **Vesper Home button** Accessibility service (choosing the default launcher is a separate step). You can unlock it from your phone without a computer:

1. On the TV, go to **Settings → Setup → Home button** and say **Yes** (or **Settings → Device & remote → Home screen & button**, and pick **With your phone**), and scan the QR code.
2. On your phone, under **Home button**, tap **Open on the TV**. Developer options open on the TV (turn on **Enable developer options** first if it's off).
3. Scroll down to **Wireless debugging**, press **OK**, and enable it. Allow debugging if prompted.
4. Right below that, pick **Pair device with pairing code** and leave the 6-digit code on screen.
5. Enter the 6 digits on your phone and tap **Set up the Home button**.

Vesper unlocks and enables the Home button service, then turns Wireless debugging back off. It uses a one-time key that isn't saved; you can remove the leftover *Vesper-Home* entry under paired devices if you like. Your other accessibility services stay untouched.

- **Stay in Vesper until step 2 finishes.** Leaving Vesper early prevents the phone from opening Developer options (just reopen the QR code if that happens).
- **Requires Wi-Fi.** Even on Ethernet, connect Wi-Fi temporarily if **Wireless debugging** won't turn on.
- **If setup fails or you stop halfway:** Wireless debugging can stay enabled; Vesper warns you so you can turn it off in Developer options.
- **Tested on:** Chromecast with Google TV (Android 14) and Android TV 14 emulator. Menu labels can vary by brand; [open an issue](https://github.com/KC900/vesper-home/issues) if yours differs.
- **Fire TV:** These steps don't work there. It takes [a computer](#fire-tv-with-a-computer).
- **Reverting:** Turn off **Vesper Home button** in Android's Accessibility settings. These steps don't change your default home app; if you changed that separately, switch it back in TV settings.

## Fire TV with a computer

For advanced users. Without this, a Fire TV still runs Vesper as an app ([what works on your TV](../README.md#what-works-on-each-tv)).

Fire TV's Accessibility menu doesn't list Vesper's **Home button** service, and Network debugging alone can't power off a Fire TV. You can enable the service over ADB from a computer. **Home** then opens Vesper, and **Remote buttons** work too. Amazon's home screen can show for a moment first. To stay on it, press Home again as soon as Vesper is there. If another app opens the TV's general settings, Vesper can come up over them: open them from Vesper's own Settings instead, under **System settings**. The service can turn the TV off too (Fire OS 7+). The setup, **Home**, **Remote buttons** and turning off were tested on a Fire TV Stick 4K Max with Fire OS 8. A Fire OS update may turn it back off.

Check your current settings first and write both answers down. These commands don't change anything:

```bash
adb shell settings get secure enabled_accessibility_services
adb shell settings get secure accessibility_enabled
```

**Does the first answer name a service,** like a screen reader? Skip the next block: it would switch that service off. Keep it in front of Vesper's with a colon between them: `adb shell settings put secure enabled_accessibility_services FIRST_ANSWER:com.vesper.home/com.vesper.home.HomeButtonService`, then `adb shell settings put secure accessibility_enabled 1`.

**Only if the first answer is `null` or empty:**

```bash
adb shell settings put secure enabled_accessibility_services com.vesper.home/com.vesper.home.HomeButtonService
adb shell settings put secure accessibility_enabled 1
```

**To undo,** put both answers back with the same `put` commands (`enabled_accessibility_services` first). If an answer was `null` or empty, run `adb shell settings delete secure` with that setting's name instead.

### Vesper's Ambient as its screensaver

A Fire TV shows Amazon's Ambient Experience. A computer can put Vesper's Ambient in its place, over other apps too. Tried on a Fire TV Stick 4K Max with Fire OS 8.1 only: Ambient came on after about five minutes, and the TV still went to sleep by itself. It may not work on every Fire TV, and a Fire OS update may bring Amazon's back.

Write these three answers down first. The commands don't change anything:

```bash
adb shell settings get secure amazon_ambient_enabled
adb shell settings get secure screensaver_components
adb shell settings get secure screensaver_default_component
```

Then set Vesper's and restart the TV:

```bash
adb shell settings put secure amazon_ambient_enabled 0
adb shell settings put secure screensaver_components com.vesper.home/com.vesper.home.AmbientDream
adb shell settings put secure screensaver_default_component com.vesper.home/com.vesper.home.AmbientDream
adb reboot
```

**Settings → Home & ambient → Ambient & screensaver → TV screensaver** now says **Vesper**.

**To undo,** put the three answers back with the same `put` commands, or run `adb shell settings delete secure` with the setting's name if its answer was `null`. Then restart the TV. Do this too if no screensaver comes on, and before you uninstall Vesper. This way back hasn't been tried yet.

## Troubleshooting

- **"App blocked to protect your device" when you install Vesper:** This is Google Play Protect. [In some countries](https://developers.google.com/android/play-protect/warning-dev-guidance) it blocks apps from outside the Play Store that can use accessibility or read notifications. Vesper can do both, if you allow it: for the Home button, and to show the song that's playing. As far as we know you can't skip that message on the TV, but you can [install Vesper from a computer](#install-from-a-computer) instead. If you see another message with **More details**, look there for **Install anyway**.
- **ADB says "unauthorized":** Accept *Allow debugging* on the TV and check *Always allow*.
- **Wireless debugging (Android 11+):** Pair once with `adb pair <ip>:<pair-port>` or `tools/windows/pair-device.bat`. The port may change after a reboot.
- **Phone setup page won't load:**
  - Make sure the phone is on the **same Wi-Fi** as the TV (not a guest network), with mobile data and any VPN turned off.
  - In Chrome on iPhone, allow **Local Network** under *Settings → Privacy & Security*, or use Safari.
  - Alternatively, press **Type TMDB key on TV** in the QR dialog.
- **Weather missing:** Set your city manually under **Settings → Home & ambient → Clock & weather → Weather location** (some ISPs and ad blockers block IP geolocation).
- **Continue watching is empty:** Open **Settings → Setup → Your apps**, press **OK** on **Stremio** or **From the apps on this TV**, and choose **Allow** when the TV asks. This lets Vesper read Nuvio, VesperTV, Jellyfin apps, Stremio (open it on the TV once), and other Watch Next apps. With more than one Nuvio app on the TV, Vesper reads one of them: the one you used last, or the one you pick under **Settings → Apps & Live TV → Player & Continue watching → Player app**. On Nuvio Arc, the row follows Nuvio's active profile within a few seconds of switching.
- **VesperTV missing under Open with… or Player app:** Opening titles requires [VesperTV 1.0.77](https://github.com/NoXqc/VesperTV/releases/tag/1.0.77) or newer ([setup steps](features.md#vespertv)).
- **Reporting a bug:** Open the phone page (**Settings → Backup & updates → Phone setup & backup (QR)**). At the bottom, **Details for a bug report** has your TV's model, Android version and layout, your player app, how many titles your apps share for Continue watching (numbers only), Vesper's version, and the last 40 things that happened around Home with their times (Home pressed, the TV on or off, Vesper in front or not), with a **Copy** button. Paste it into your report. It holds no keys, links or names, and Vesper sends nothing itself.
- **Plain recovery screen ("Vesper Home kept stopping"):** If Home crashes 3 times in 5 minutes, Vesper shows a plain fallback list of your apps plus **Android settings**, **Vesper settings**, and **Try Vesper again**. **Try Vesper again** gives you one attempt. Installing a newer build brings Home back (check **Vesper settings → Backup & updates → About & updates** or undo your last settings change). The bottom line prints a local error summary you can include in a bug report (nothing is sent automatically).
- **Home button resets to Google TV after an update:** On Android 13+, updating from v1.7.1 or older via **Install now** can disable and lock **Vesper Home button**, and installing via Downloader can still do the same. [Unlock it with your phone](#unlock-the-home-button-with-your-phone). In-app updates *from* v1.7.2 onwards leave Accessibility enabled.
- **Home button stops working after force-stop:** Force-stopping Vesper disables its Accessibility service, and some TVs do that themselves. Home then shows **Switched off by the TV**: press **OK** on **Turn it on again**. **Left** or **Right** goes on to the films, and after five times it stops asking. Later, re-enable **Vesper Home button** under **Settings → Device & remote → Home screen & button**, or run `tools/mac/use-vesper-home.command` / `tools/windows/use-vesper-home.bat`.
- **Don't switch off your TV's own home screen,** with another app or from a computer. Two people did, and their TV stayed on the start logo after a restart. Vesper doesn't need it off.
- **Home button won't switch to Vesper at all:**
  - **Android TV / Google TV (Android 13+):** If **Vesper Home button** is greyed out as a *restricted setting* or snaps back off, [unlock it with your phone](#unlock-the-home-button-with-your-phone), or over ADB run `adb shell appops set com.vesper.home ACCESS_RESTRICTED_SETTINGS allow` and enable it in Accessibility (or run `tools/mac/use-vesper-home.command` / `tools/windows/use-vesper-home.bat`). Without Network debugging (which Google TV 13+ doesn't have), **Settings → Device & remote → Home screen & button** takes you to the phone steps, or to Accessibility when going back.
  - **Fire TV:** Fire OS doesn't allow custom default launchers, so the Home button opens Amazon's home screen first. Open Vesper from **Your Apps & Channels** (pin it near the front), or enable its Accessibility service over ADB from a computer: Home then opens Vesper, and **Remote buttons** work too. Turning the TV off goes through that service too; Network debugging alone can't do it ([Fire TV with a computer](#fire-tv-with-a-computer)).

## Credits and licence

Vesper started as a fork of [Horizon Home Kit](https://github.com/jyotiprakash101/horizon-home-kit) by jyotiprakash101 (MIT), originally built for an XGIMI projector. After rebuilding Home, Settings, search and details, and adding Shield controls and the Mac toolkit, it grew into its own launcher. The optional Live TV guide and Windows scripts still originate from Horizon Home Kit.

- **Sports Hub (this fork):** from [BeyondtheHorizon Home Kit](https://github.com/azmodeus99/BeyondtheHorizon-Home-Kit) by azmodeus99 (MIT). Match data comes from [ESPN](https://www.espn.com), team pictures from [TheSportsDB](https://www.thesportsdb.com) and Wikimedia, highlights from YouTube. Club and league logos belong to their owners.
- **Control Center, recent apps, Boost RAM and the Sporthub button's look (this fork):** adapted from [Lumiere TV](https://github.com/SA7ANI/Lumiere-TV) by SA7ANI (GPL-3.0).
- **Veil:** Parts of Vesper are based on [Veil](https://github.com/trbrnt/Veil) by trbrnt (GPL-3.0) via Horizon Home Kit, including the themes and palettes, base typography/glass values, and the initial artwork-colour extraction and Home button service.
- **Movie & TV metadata and artwork:** [TMDB](https://www.themoviedb.org). *This product uses the TMDB API but is not endorsed or certified by TMDB.* Which service has a title comes to TMDB from [JustWatch](https://www.justwatch.com).
- **Weather & location:** [Open-Meteo](https://open-meteo.com), [ipapi.co](https://ipapi.co), [GeoJS](https://www.geojs.io), and [ipwho.is](https://ipwho.is).
- **Players:** [Nuvio](https://nuvio.tv), Nuvio Arc, and [VesperTV](https://github.com/NoXqc/VesperTV).
- **Live TV channels & EPG:** [iptv-org](https://github.com/iptv-org), [Free-TV/IPTV](https://github.com/Free-TV/IPTV), [AdeelWajid/iptv_validated_list](https://github.com/AdeelWajid/iptv_validated_list), [i.mjh.nz](https://github.com/matthuisman/i.mjh.nz), [epg.pw](https://epg.pw), and epgshare01.
- **Backdrops and logos of many streaming services:** [Prism Wallpapers](https://github.com/bramst0ne/prism-wallpapers) by bramst0ne, now [Facet](https://github.com/prsmstudio/facet) by PRSM Studio. Used with permission; not under Vesper's GPL-3.0. The film art and the services' logos in them belong to their owners.
- **Fonts:** Manrope, and STIX Two Text for big names (both SIL Open Font License 1.1).

Licensed under **GPL-3.0** ([`LICENSE`](../LICENSE)). Third-party notices for Horizon Home Kit (MIT), Veil, Manrope, STIX Two and Prism Wallpapers are in [`NOTICE`](../NOTICE), with the font licences in [`OFL-Manrope.txt`](../launcher/assets/licenses/OFL-Manrope.txt) and [`OFL-STIX-Two.txt`](../launcher/assets/licenses/OFL-STIX-Two.txt) (all four are bundled inside the app as well). Not affiliated with NVIDIA, Google, XGIMI, TMDB, Nuvio, VesperTV, or any streaming service. Vesper hosts no video: films and shows open in your player app, and Live TV plays from the guide or your own sources.
