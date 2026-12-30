# Vesper Home · Features & Live TV

Full overview of what's in Vesper Home 1.10.0. Back to the [README](../README.md), or see [Help & privacy](help-and-privacy.md) and [Build & tools](build-and-tools.md).

## Home

- **Spotlight:** Full-screen trending, new and popular movies and shows with official title logos and "Because you watched…" picks. Set a content region (*Auto* uses your TV's country) for local releases and country-specific picks. **New at home** highlights digital releases from the last 45 days in your region. Any speed you pick under **Settings → Spotlight & feeds → Spotlight → Change title every** holds day and night; on the default speed, Evening mode slows rotation from 12 s to 20 s after sunset. The Spotlight keeps rotating while you rest on **More info**. In the Cinema Dock layout it also does on your apps in the dock, **All apps** and the top bar's buttons, but it stays put on **Live TV**.
  - **Second country:** Under **Settings → Spotlight & feeds → Language & region → Second country**, movies and series made in a second country take turns with your region's in the Spotlight (labelled "From \<country\>"), and service pages add **Series from** and **Films from** rows for it. Release dates and services still follow your main region. Needs a TMDB key.
  - **What it shows:** Under **Settings → Spotlight & feeds → Spotlight**, choose movies, series or both and set a **Minimum rating**. **New titles every** fetches a fresh set at fixed times (every 6 hours means at 0:00, 6:00, 12:00 and 18:00); **Change title every** is how long each title stays.
  - **Titles from:** Under **Settings → Spotlight & feeds → Spotlight → Titles from**, each profile can feed Spotlight (and Ambient) from **Vesper's picks**, **Continue watching** (with episode progress), **Watchlist**, or a movie/series add-on list. Custom lists show in their own order without filters or For you mixed in, and fall back to Vesper's picks if empty. Doubles and titles without artwork are skipped.
  - **Language and region:** **Content language** is per profile and sets the language of titles and descriptions where TMDB has them. **Content region** is for the whole TV and sets local release dates, the streaming services' rows and **New at home**. Both are under **Settings → Spotlight & feeds → Language & region**.
- **Cinema Dock:** Holds up to 10 of your apps alongside an optional **Live TV** tile (toggle under **Settings → Apps & Live TV → Live TV → Live TV on Home**) and **All apps**. Hold **OK** on an app on Home or in All apps to add it to the dock, take it off, move it left or right, hide it, or open App info.
- **All apps:** Your apps in groups: Watch, Play, Listen, Tools and Everything else. Hold **OK** on one and pick **Add to dock**. The dock holds up to ten apps. An app on a USB drive goes away with the drive and comes back by itself, in its old place. Use **Change order** to sort a group with the arrows (shared across profiles). Apps you installed yourself can go with **Uninstall** in the same menu (Android asks first). Hidden apps come back under **Settings → Apps & Live TV → Player & Continue watching → Hidden items**.
- **Clock menu:** Go **Up** from **More info** to the clock and press **OK** to choose what shows there: **Date** (off by default), **Weather**, **Song at the top** and **24-hour clock**. In the **Classic layout** the clock is at the top right, next to the buttons. With Continue watching and the Watchlist both on Home, the film's title stands to its left; when it gets full there, the song goes first and then the date.
- **Hold OK on Home's buttons:** The **profile picture** switches to the other profile (or lists the names when there are three or more), **Search** starts listening straight away, **HDMI** goes to the input you last picked in Vesper, and **All apps** offers the last app you opened that isn't on the Cinema Dock.
- **Quick menu:** Hold **OK** on the Settings gear on Home for **Turn off**, **Sleep timer**, **Wi-Fi**, **Sound**, **Bluetooth**, **Night dim**, **Recent apps**, and system settings. **Night dim** makes Home about a quarter darker until the morning, also after a film; the TV guide, Settings and other apps keep their own brightness. What your TV can't do isn't in the menu: **Sound** isn't there on the Shield and on Fire OS 8, where an app can't open the sound panel. **Recent apps** opens the TV's own screen where it has one and **Vesper Home button** is on, as on the Shield; anywhere else it's a small list from Vesper, there once you've opened an app. [What works on your TV](../README.md#what-works-on-each-tv) has the rest.
- **HDMI:** On a TV that tells Android about its HDMI inputs, an **HDMI** button stands at the top of Home, with a list to pick from if there are several. Whether it's there, and whether the TV really switches, depends on the TV. Hide it under **Settings → Home & ambient → Dock & apps → HDMI button**.
- **Shelves:** On Cinema Dock, pressing **Down** opens one shelf at a time (a small label underneath shows the next shelf). **Up** steps back, **Back** returns straight to the dock, and each shelf remembers your position until you return to the dock. Turn off **Settings → Home & ambient → Shelves & lists → One shelf at a time** so **Down** opens three shelves together, or turn on **Each list on its own shelf** so the Watchlist, For you and each add-on list get their own shelf instead of one with a switch. **Settings → Home & ambient → Shelves & lists → Order of the rows** sets what comes first: press the rows one after another, in the order you want. They are Continue watching, the Watchlist (with your other lists), your Nuvio collections and the streaming services. Turn off **Settings → Home & ambient → Dock & apps → Cinema Dock layout** for the Classic layout, which always shows all rows at once; there, **Apps row first** puts your apps above the streaming services.
  - **Continue watching:** Pulls progress from Nuvio, Stremio, VesperTV, Jellyfin apps (Wholphin, Moonfin, Zerk Play) and other Android Watch Next apps (saved-only watchlist items stay in their own app). Resumes in the source app and shows time left or percent watched. Nuvio titles load full-size TMDB backdrops when you have a TMDB key; other apps use the art they provide. Hold **OK** on a card to hide it. For about four seconds **Back** undoes that; later, hidden titles come back under **Settings → Apps & Live TV → Player & Continue watching → Hidden items**. Which other apps show up here is up to you, under **Settings → Apps & Live TV → Player & Continue watching**: **Fill in from other apps** switches them on or off, and **Apps that fill in** picks which ones. **Where your titles come from**, at the bottom of that page, says how many titles each app has for Vesper now and when you last watched there. An app that went quiet stays in the list with none, so you see which one it is.
  - **Watchlist / For you:** Press **+ Watchlist** on a title's page to save it to your profile. It holds 300 titles; when it's full, Vesper says so. The newest 40 are on Home, and with more than that the row ends with **See all**: the whole list as a page of posters, with how many titles the list has at the top left. It can be [one list with Nuvio](#one-watchlist). Next to your saved titles are local **For you** recommendations, generated on your TV from what you watch and save. You can also add up to 10 movie/series lists from **Stremio-compatible add-ons** (up to 30 titles each): paste the add-on's link [on the phone page](#stremio-compatible-add-ons) first, then pick its lists under **Settings → Spotlight & feeds → Add-ons & lists → Lists from add-ons**. With VesperTV 1.0.78-dev.1404 or newer on the TV (a test build for now), **Today's games** can be one more of these lists: a card for each game from your leagues, with the time or the score, and **OK** opens it in VesperTV. It's off until you switch it on, right below the add-on lists, and only there while VesperTV shares its games with the TV and Vesper has **Continue watching access** (in the setup checklist). A list that the add-on sends in pages, or with more than those 30 titles, ends with **See all**, which opens it as a page of posters (up to 500 titles), with how many titles the list has at the top left. Rather have it in front? **Settings → Home & ambient → Shelves & lists → See all card** puts it at the start of every row, also on the streaming pages. **OK to switch**, at the start of the shelf, goes from one to the next. Hold **OK** on a pick for **Not interested**. **Mix For you in spotlight** and **For you picks**, under **Settings → Spotlight & feeds → For you**, decide whether they show in the Spotlight, or at all.
  - **Nuvio collections:** <a id="nuvio-collections"></a>Export your collections in Nuvio. Then press **OK** on **Settings → Home & ambient → Shelves & lists → Nuvio collections**, scan the code with your phone and pick that file under **Nuvio collections**. Each collection gets its own shelf, with a tile for every folder, and **OK** opens the folder's lists as rows. The add-ons that fill them have to be in Vesper too; if one is missing, the folder says which. Vesper shows up to 20 collections with 60 folders each, the same for every profile. With **One shelf at a time** off, three shelves are on screen, two at the Large size, and **Down** past the last one brings the next. In Classic, which shows all its rows at once, one collection can take the place of the streaming services. Only lists from add-ons can be shown for now. In that same place in Settings you then choose which ones show, or which one in Classic; what you hide stays hidden when you pick a new file. The rows in a folder have the names your add-on gives those lists; one without a name says **Films** or **Series**. After a change in Nuvio, pick the new file: **Add or remove with your phone** is in that list too. **Remove** on the phone page takes the collections away.
  - **22 streaming services:** Browse Top 10, popular, new and top-rated rows; which rows there are depends on the service and your region (for discovery only; no subscriptions or streams included). With a TMDB key, a row that has more than its 20 titles ends with **See all**, which opens it as a page of posters (up to 500 titles), with how many titles the list has at the top left. Hold **OK** on a service to pin it to the front or hide it. To hide them all, turn off **Settings → Home & ambient → Shelves & lists → Streaming services shelf**.
  - **Recently opened:** For players that don't share what you're watching (such as Nuviofy while its own **Row on the TV home screen** is off, or Stremio on a TV where Vesper can't read its row), the last 12 movies and shows you opened from Vesper, in Continue watching's place. It has no progress, because the player doesn't tell. It stays away once your player has shared something, and while another app fills Continue watching. Hold **OK** to remove one or clear them all, or switch it off under **Settings → Apps & Live TV → Player & Continue watching → Recently opened**.
- **Details & people:** Logo, rating, age rating, running time with when it would be done, synopsis, trailers, collection order (**More from \<collection\>**), **More like this**, regional release dates or the next episode's air date, **Open with…** ([Choose a player](#choose-a-player)), and full cast/director filmographies. In Nuvio (1.1.1 or later), Nuvio Arc (1.2.0-arc.6), Nuvio KE (1.4.0), Notflix (1.1.0-beta.5), Nuvio Echo (1.1.0-beta.6) and NuvioTV Custom (1.0.1), **Open** on a movie goes straight to its list of streams; you pick one there. In other Nuvio apps it opens the movie's own page. Shows open on their own page.
- **Search:** Voice (remote microphone) or keyboard search across movies, shows, people, and installed apps. Or press **Phone** in Search and scan the code to **type on your phone**: the results show on both, and a tap on your phone opens the title on the TV (same Wi-Fi; needs a TMDB key).

<p align="center">
  <img src="../screenshots/v6-for-you.jpg" alt="For you picks alongside the Watchlist, built on the TV itself" width="100%">
  <br>
  <sub><b>For you.</b> On-device recommendations generated from your Watchlist and Continue watching.</sub>
</p>

## Choose a player

Vesper is for finding something to watch. Films and shows play in your own player app, with your own sources.

- **Your default:** Pick it under **Settings → Apps & Live TV → Player & Continue watching → Player app**.
- **Another one for one title:** The button on a title's page says where it goes, like **Open in Nuvio** (just **Open** when the app's name is long). Hold **OK** on it and pick from **Open with…**. Your default stays as it was.
- **Which players:** Nuvio (including Arc, KE, One, Enhanced, Echo, Custom and Notflix), Stremio, VesperTV, [WuPlay](https://github.com/wuplayapp/wuplay-releases) and [STRMR](https://github.com/strmrdev/strmr-releases) can open a title directly. In WuPlay, make a profile first; in STRMR, sign in first. Until then you see that screen instead of the title. [Jellyfin](https://github.com/jellyfin/jellyfin-androidtv) opens with the title already searched, and OK opens it: it has no link to a film's page on your own server. A film that isn't on your server isn't found. Plex and Kodi can go in the dock like any other app, but Vesper doesn't browse their libraries.
- **Who shares progress:** VesperTV, Stremio and compatible Nuvio and Jellyfin apps fill Continue watching. Stremio does so through a row it keeps for the TV's own home screen: open Stremio on the TV once and it fills. That row doesn't say when you watched something, so what was already in it comes after the titles that do have a time, until you watch on. Vesper can't tell Stremio profiles apart. What you start there counts for whoever is on in Vesper. For a player that shares nothing there's **Recently opened** ([Home](#home)).

### VesperTV

[VesperTV](https://github.com/NoXqc/VesperTV) is a separate free, open-source IPTV and media player for Android TV by another developer (the shared name is a coincidence). Opening titles in it needs [VesperTV 1.0.77](https://github.com/NoXqc/VesperTV/releases/tag/1.0.77) or newer.

- **Open titles in VesperTV:** Hold **OK** on a movie or show and pick **Open in VesperTV** (or **Open with…**), or make it your default under **Settings → Apps & Live TV → Player & Continue watching → Player app**. It opens the title's page in VesperTV, or tells you if none of your playlists or add-ons there have it.
- **Continue watching:** With **Continue watching access** and **Fill in from other apps** on, what you play in VesperTV shows up on Home and resumes on **OK**. Titles you only saved there stay in VesperTV.
- **Live TV:** Set **Settings → Apps & Live TV → Live TV → Live TV opens → Another app…** to VesperTV if you want the Live TV tile (and a remapped **Live TV** button) to open it.

## Look and feel

- **Interface size:** Pick **Compact**, **Normal** or **Large** under **Settings → Look & feel → Size & motion → Interface size** to scale text, cards and the dock across every screen (titles and outer margins stay fixed). In the Classic layout, **Large** makes only the text in Home's rows (app names, titles and headings) and the clock, date and weather at the top bigger. Its four rows leave no room for larger cards.
- **Dock shape:** Make the apps in the Cinema Dock **Square** (as it comes), **Round**, **Wide** or **Pill** under **Settings → Home & ambient → Dock & apps → Dock shape**. Wide and Pill show an app's own wide picture; an app without one shows its icon. When many wide apps don't fit, they all get a little smaller together.
- **8 glass themes:** Ember, Veil, Aurora, Haze, Glacier, Bloom, Mono and Gilded, with optional backdrop tinting (**Settings → Look & feel → Theme & icons → Colours from artwork**).
- **Finish:** Choose **Frost** (dark glass), **Crystal** (clear glass; bends the backdrop at the edges on Android 10+) or **Basalt** (matte dark stone) per profile under **Settings → Look & feel → Theme & icons → Finish**.
- **Atmosphere:** Optional effects under **Settings → Look & feel → Backdrop & atmosphere → Atmosphere**: Live Weather, Special Days, Christmas, Storm, Cosy, Cinema Night and Autumn. For Live Weather, set your city under **Settings → Home & ambient → Clock & weather → Weather location**.
- **Evening mode:** After sunset, the backdrop gets warmer and dimmer, also in Vesper's Ambient when it's the TV's screensaver.
- **Posters and edges:** **Poster labels** shows the title and year on posters (on a streaming service's page and in See all only when it's always on: the name is at the top there), and **Screen edge margin** makes room if your TV crops the edges. **Only whole cards** (off at first) leaves out the bit of the next card at the edge of a row: one comes in as another goes out. All three are under **Settings → Look & feel → Size & motion**.
- **Custom wallpapers:** Upload up to 20 images via **Phone setup & backup (QR)**, then pick **Settings → Look & feel → Backdrop & atmosphere → Backdrop → Your wallpapers**. Everyone on the TV shares them.
- **Icon packs:** Apply compatible Android icon packs (ADW/Nova format) under **Settings → Look & feel → Theme & icons → Icon pack**. Icons you upload from your phone, also for Live TV, All apps and Settings, keep priority.
- **Welcome animation:** Short 5-second starry intro on startup that ends with its star landing on **All apps** (skip with any button except volume/mute; toggle under **Settings → Look & feel → Size & motion → Welcome animation**).
- **Focus & Reduced motion:** Smooth gliding focus ring that stays on your card across refreshes, with a light in the artwork's colour that runs around it once on the Cinema Dock, **More info** and the top bar. Enable **Settings → Look & feel → Size & motion → Reduced motion** (per profile) to disable the gliding ring, that light, card zoom, shelf slides, smooth scrolling, and backdrop drift. It counts on every page: nothing grows, slides or fades in Search, on a film's page, on the service pages, in All apps, **Who's watching**, the TV guide and the hold-OK menus either.
- **Pictures without text:** When TMDB marks a film's normal picture as having text on it, Home, Ambient and Details use its best picture without. People mark those by hand, so one with text can still slip through.
- **Auto-contrast over bright art:** Adds a soft shade only behind the title or clock when the backdrop is bright there, on Home and in Ambient.
- **VPN at the top:** While Android reports a VPN, a small **VPN** stands beside the time and the weather on Home. Nothing to set up. A VPN on your router doesn't show.
- **Song at the top:** Under **Settings → Home & ambient → Music → Song at the top**, show what's playing as **Song and artist**, **With the cover** or **Only the cover**, in the clock capsule on Home and as a quiet line in Ambient (off by default; needs Android's Notification access, see [Help & privacy](help-and-privacy.md#privacy); not on Fire TV).
- **Low-memory TVs:** On TVs with 2 GB of memory or less, such as Fire TV Sticks, Home frees backdrop/poster bitmaps while another app is open, prioritizes visible cards, and keeps backdrop images in their own share of the cache so they don't push posters out.
- **Settings & Search settings:** Two-panel layout with 6 pages (**Look & feel**, **Home & ambient**, **Spotlight & feeds**, **Apps & Live TV**, **Device & remote**, **Backup & updates**) plus **Profiles** on top and a system settings shortcut at the bottom of the left column. Each page shows a few subjects, with what you've set under the name; **OK** opens one as a short page of its own, **Back** returns to it. Per-profile options show a small name badge when multiple profiles exist. Rows that don't apply to your setup are hidden. Use **Search settings** (voice or keyboard) to jump straight to any option. **Settings → Backup & updates → What's new** shows the new things in this version one by one.
- **Languages:** Follows your TV's language across Dutch, French, German, Italian, Spanish, Portuguese (Brazil) and Polish, otherwise English. If a translation reads wrong, [open an issue](https://github.com/KC900/vesper-home/issues). Titles and descriptions follow **Content language**.

<p align="center">
  <img src="../screenshots/v6-welcome.jpg" alt="The starry Vesper welcome when the TV turns on" width="100%">
  <br>
  <sub><b>Welcome animation.</b> Brief startup intro that fades into Home after about five seconds.</sub>
</p>

<p align="center">
  <img src="../screenshots/v13-settings.jpg" alt="Settings on its Home &amp; ambient page: five subjects, each with what's set under its name, and the highlight on Music" width="100%">
  <br>
  <sub><b>Settings.</b> Six pages on the left. Each shows a few subjects with what you've set under them, and <b>OK</b> opens one.</sub>
</p>

## Ambient, sleep timer and Bedtime

- **Ambient mode:** Off until you pick a time under **Settings → Home & ambient → Ambient & screensaver → Ambient mode after**. Then the buttons fade away and the artwork stays, with the title's logo, or its name, quietly in a corner. On the same page, **Clock in Ambient mode** keeps the clock and weather, and **Art-Frame backdrop rotation** changes the picture, or your own wallpaper, every minute. A movie or show that comes around again can show another clean backdrop (with a TMDB key).
  - **While music plays:** Choose **Album cover** under **Settings → Home & ambient → Music → While music plays** and the song's cover fills Ambient instead, large, in a soft glow of its own colours, with the song and the artist under it. The music stops, and the pictures come back. It needs Android's Notification access, like [Song at the top](help-and-privacy.md#privacy), so not on a Fire TV, and a music app that shares the cover itself.
  - **OK** over Home opens the page of the title you see. As a screensaver over another app, **OK** just wakes the TV.
  - In Home's Ambient, **Left** and **Right** go back and forth between the pictures, and your remote's music buttons go to the app that's playing. Ambient stays up. **Up**, **Down** and **Back** bring Home back. As the TV's own screensaver, any button ends it.
- **As the TV's screensaver:** Set it under **Settings → Home & ambient → Ambient & screensaver → TV screensaver**. On Android TV and the Shield, pick **Vesper Ambient** in the TV's own screensaver settings. On Google TV, pick **Use Vesper's Ambient**, which needs Network debugging or ADB from a computer. A Fire TV with Amazon's Ambient Experience always shows that one, over Vesper's Home too. On our Fire TV Stick 4K Max it starts after five minutes, before Vesper's can come on by itself. Once **Ambient mode after** is set, **Back** on Home starts Vesper's at once. A computer can put [Vesper's Ambient in its place](help-and-privacy.md#vespers-ambient-as-its-screensaver), which worked on ours.
- **Sleep timer:** At the bottom of Settings: 30, 60 or 90 minutes, or **After** the title you're watching, plus 3 minutes for the credits, when Continue watching knows how much is left. For a time on the clock, hold **OK** on the gear on Home and pick **Sleep timer → Choose a time…**. While it runs, you can add time or cancel it from Home.
- **Bedtime:** A daily time to turn off, under **Settings → Device & remote**. An hour before, a countdown on Home lets you add time or cancel for the night, and you can always turn the TV back on. On Android 12 and 13 it uses Android's **Alarms & reminders** permission; with that off for Vesper, the TV may turn off about 10 minutes late, or later in power-saving mode.
- **What turning off needs:** On the Shield and other Android TVs, **Vesper Home button** (Android 9 and newer) or **Network debugging**. On Google TV with Android 13 and newer, **Vesper Home button**, because there's no Network debugging. On a Fire TV, Network debugging alone can't do it; the service you can [switch on with a computer](help-and-privacy.md#fire-tv-with-a-computer) can.

## Profiles and backups (optional)

- **Family profiles:** Add people under **Settings → Profiles**. Each profile has its own Watchlist, **For you** picks, Continue watching, Live TV favourites, theme, atmosphere, finish, content language, and spotlight settings (marked with a small name badge in Settings). Everything else (TMDB key, content region, weather, player app, playlist, add-ons, installed apps) is shared. Switch from the avatar beside Search or enable **Ask who's watching on wake**.
- **Independent from player profiles:** Switching profiles in Vesper doesn't change the profile inside Nuvio or another player app.
- **Avatars:** Pick a colour and initial, one of 24 built-in avatars, or upload a photo from your phone (stored locally on the TV).
- **Your apps:** <a id="your-apps"></a>**Settings → Setup → Your apps** lists the apps you already use, with how each is now: Nuvio, Stremio, Jellyfin, Simkl and MDBList. **OK** on one that isn't connected shows how, with three small pictures and the question; on one that is, it goes to where you set it. **Connect your apps**, right below it, has a page for each of them: what it adds, and how to connect it. After the update to 1.10 that comes by itself once. Stremio only needs **Allow** when the TV asks, and Jellyfin's page asks whether your films should open there. On a Fire TV there's nothing to connect for Stremio: no app shares what you're watching there.
- **Nuvio Connect:** <a id="nuvio-connect"></a>**Settings → Apps & Live TV → Connections → Nuvio Connect** shows a QR code: scan it, sign in to your Nuvio account on your phone, and link each Nuvio profile to a profile in Vesper on the TV. **Type it here** does the same with the remote. From then on everyone's Continue watching comes from their own Nuvio profile, also what they watched on a phone, and **OK** opens that very film or episode. It takes a TMDB key and a Nuvio account with a password (you can set one at nuvio.tv). What you stop on a phone shows up on Home by itself, usually within 15 seconds. For that Vesper asks Nuvio every ten seconds whether anything changed, as long as Home is on screen. In Ambient it doesn't, but it does as soon as you leave it. A title you mark as watched in Nuvio follows within five minutes, or right away when you come back from Nuvio. After four hours without a button, Vesper only looks every 15 minutes, until you press one. The row has the last two months, twelve titles at most; other apps' titles stay next to them. A Nuvio profile with a PIN stays out. It shows what was watched in Nuvio itself, not what a tracking service knows from elsewhere, and no anime that Nuvio knows by a number of its own. For this Vesper only reads: it changes nothing in Nuvio. Is someone missing in Nuvio? Add them there with **Add Profile**, then open this page again: the new profile is there, to add or to link. The same page has who is who, [one Watchlist with Nuvio](#one-watchlist) and **Disconnect**. If Nuvio ends the sign-in, what was last read stays until you've signed in again there.
- **One Watchlist with Nuvio:** <a id="one-watchlist"></a>When you connect Nuvio, Vesper asks whether your Watchlist and your library in Nuvio should be one list. One answer counts for everyone you've just connected. Everyone keeps their own list, and can change it for themselves on Nuvio Connect's page. With one list, what you save or remove in Vesper is saved or removed in Nuvio too, also on your phone, and the other way round. What you save or remove on your phone is on Home within a minute or so. Vesper shows the newest 300 films and series; what you've finished or stopped watching in Nuvio stays there, but not on the Watchlist. A title that Vesper only knows by its name stays in Vesper. Without internet you can save, but not remove what's in Nuvio. If ten or more titles you saved in Vesper are in Nuvio and its library is suddenly empty, Vesper keeps its list until there's something in Nuvio again. Keep two lists if Nuvio shows your library from another service, like Simkl or MDBList. Switched off or disconnected, they're two lists again: yours is all you saved in Vesper, also when that's more than 300, and nothing changes in Nuvio.
- **Simkl:** <a id="simkl"></a>**Settings → Apps & Live TV → Connections → Simkl** is for whoever keeps track of what they watch at simkl.com, with a player that puts nothing on the TV itself. Scan the QR code and say yes on your phone. From then on your Continue watching comes from your Simkl account: what you stopped halfway, and the next episode of what you're watching. Everyone connects for themselves. It takes the place of your player's own list, and of Nuvio Connect, for you alone; other apps' titles stay. It takes a TMDB key, and a player that tells Simkl what you watch: Vesper doesn't. Vesper looks when Home comes up and when you press a button there, at most once every 15 minutes, and right after you come back from your player. It can't follow by itself like Nuvio Connect, because Simkl doesn't want apps to keep asking when nobody is using them. The row has the last two months, twelve titles at most. **OK** opens the title in your player, on that episode where the player can do that. An anime episode has its number on the card only when Vesper is sure which one it is; without one, its page opens. Vesper only reads: it changes nothing at Simkl. **OK** on Simkl again has **Disconnect**.
- **MDBList:** <a id="mdblist"></a>**Settings → Apps & Live TV → Connections → MDBList** does the same for whoever keeps track of what they watch at mdblist.com. Scan the QR code and say yes on your phone, and your Continue watching has what you paused there and what's next in its own list. As long as Home is on screen, Vesper looks every two minutes. That becomes every 15 minutes after four hours without a button, or when your account has fewer than 300 questions left for today (a free one gets 1,000 a day, for all your apps together). The rest is as with Simkl: everyone connects for themselves, it takes a TMDB key and a player that tells MDBList what you watch, and Vesper only reads. Everyone has one of the two: connect the other one, and that takes its place.
- **The same title in two apps** is one card: the one you watched last. Vesper goes by the title's number at IMDb or TMDB where both apps give one, and by its name where they don't.
- **Everyone's own Continue watching, without Nuvio Connect:** A new title goes to whoever is on in Vesper. Nuvio puts only one person's list on the TV, so Vesper keeps everyone's last one (up to twelve titles): after a switch your own row is there at once. For that, each person opens Nuvio once first. What you watched on a phone shows after Nuvio has been open on the TV, and a title you've finished can stay a little longer: hold **OK** on it to hide it. If everyone at home shares one Nuvio profile, little changes.
- **Whose is it:** Titles from before there were profiles are everyone's until you sort them. Hold **OK** on a card and pick **Whose is this?**: someone's name, **Everyone** or **Not mine**. A series you both watch is best set to **Everyone**; opening it from someone's own row also adds it to theirs. A title you give someone stays in their row until they've finished it in their own Nuvio, or hide it.
- **Nuvio asks who's watching:** After you switch in Vesper, Nuvio starts fresh the first time, so it asks who's watching, and what you watch counts for the right person. As long as nobody switches, it doesn't ask. With **Remember Last Profile** on in Nuvio's own settings it doesn't ask either, and goes on as the last person.
- **Backup & restore:** Save settings, profiles, watchlists, Live TV favourites, and avatar photos to a single file on your phone. Scan the code under **Settings → Backup & updates → Phone setup & backup (QR)**, open **Backup & Restore** and tap **Download backup**. To put it back, on this TV or another one, scan that TV's code and tap **Restore from file**. Your keys, your playlist, guide and add-on links, and your Nuvio collections are excluded unless you opt in (with optional AES-256 passphrase encryption). Your own Live TV address, if you set one, always goes along as plain text, so keep passwords out of it. Custom wallpapers and the TV-only **Hide this on Home** switch stay out of backups.

<p align="center">
  <img src="../screenshots/v5-profiles.png" alt="Who's watching? profile picker on Vesper Home" width="100%">
  <br>
  <sub><b>Who's watching?</b> Shows when the TV wakes up, if you switch that on.</sub>
</p>

<p align="center">
  <img src="../screenshots/v5-avatars.png" alt="Avatar chooser with built-in icons and phone photos" width="100%">
  <br>
  <sub><b>Avatars.</b> 24 built-in icons, initials, or a photo uploaded from your phone.</sub>
</p>

## NVIDIA Shield controls

- **Home button:** With **Vesper Home button** enabled in Accessibility (never reads the screen), single-press opens Vesper, double-press opens recent apps, and hold opens All apps. Over a screensaver, Home ends it and opens Vesper. If the TV switches the service off, Home says so, with a button that helps to turn it on again. A TV without a recent apps screen of its own, or where it doesn't come up, gets a small list from Vesper: the six apps you used last. On a Fire TV, double-press leaves you on Amazon's home screen, and the list is under **Recent apps** in the quick menu. **OK** opens one as you left it; closing apps isn't possible there. On Android 13+, [unlock it with your phone](help-and-privacy.md#unlock-the-home-button-with-your-phone).
- **Remote buttons:** Under **Settings → Device & remote → Remote buttons**, remap spare keys to any app, **All apps**, **Live TV**, Vesper settings, **Vesper Home**, or disable them (works inside any app). Core keys (Home, Back, D-pad, OK, volume, mute, power) stay untouched. Requires **Vesper Home button** (on a Fire TV, that takes [a computer](help-and-privacy.md#fire-tv-with-a-computer)), with **Fix for holding Volume** off, as it comes. The Shield's Netflix button can get another job too, and Netflix stays installed.
- **Netflix button kill switch:** **Disable Netflix button** under **Settings → Device & remote → Remote buttons** **also disables the Netflix app** while enabled (sign-in and data stay intact; turning it off brings Netflix back). Leave it off if you use Netflix.
- **Storage & device tweaks:** Under **Settings → Device & remote**, **Storage** shows the free space, clears app caches (you stay signed in) and lists the **Biggest apps**. **TV changes** has **Animation speed**, and turns off **Google TV recommendations** on TVs that have that row. Below it, **Uninstall Vesper** restores Google's launcher cleanly.
- **Ad & tracker blocking:** With your own NextDNS profile, for the whole TV. What it blocks depends on that profile.
  1. Copy the profile ID from your NextDNS account. On the phone page, open **Advanced (Live TV & NextDNS)**, paste it into **NextDNS Profile ID** and save.
  2. On the TV, turn on **Settings → Device & remote → TV changes → Ad & tracker blocking** and confirm. If the TV already uses another private DNS, Vesper names it and asks before replacing it. The same row turns it off again.

> [!NOTE]
> System-level tweaks (**Disable Netflix button**, **Ad & tracker blocking**, **Animation speed**, **Clear app caches**, **Google TV recommendations**) require **Network debugging**. NVIDIA Shield and most Android TV boxes have it; Google TV devices with only Wireless debugging don't.

## More screens

<details>
<summary><b>Streaming services, cast pages, search, All apps and Live TV</b></summary>

<br>

<p align="center">
  <img src="../screenshots/v10-service.jpg" alt="The Apple TV+ page with a row of popular films that ends in See all" width="100%">
  <br>
  <sub><b>Streaming services.</b> New releases, popular picks and Top 10 where available. <b>See all</b> opens the whole row.</sub>
</p>

<p align="center">
  <img src="../screenshots/v4-person.png" alt="A cast and director page with bio and filmography" width="100%">
  <br>
  <sub><b>Cast and directors.</b> Short bio and full filmography.</sub>
</p>

<p align="center">
  <img src="../screenshots/v13-search.jpg" alt="Search with two letters typed: an app, five films and series with their year and rating, and the chosen film below, with buttons for voice and for typing on your phone" width="100%">
  <br>
  <sub><b>Search.</b> Say it, type it, or press <b>Phone</b> to type on your phone. It finds movies, shows, people and apps.</sub>
</p>

<p align="center">
  <img src="../screenshots/v4-all-apps.png" alt="All apps grouped by category with Cinema Dock order strip" width="100%">
  <br>
  <sub><b>All apps.</b> Grouped by category, with hide, pin, and dock sorting.</sub>
</p>

<p align="center">
  <img src="../screenshots/v13-tv-guide.jpg" alt="The TV guide with the channel’s picture, what’s on now and later, and the time on a red line" width="100%">
  <br>
  <sub><b>Live TV (optional).</b> Channel guide with live muted previews.</sub>
</p>

</details>

## Live TV (optional)

Go to **Settings → Apps & Live TV → Live TV → Open TV guide** and pick a country at the top to browse free public channels. No playlist or server needed.

- **The tile on Home:** On the Cinema Dock, resting on **Live TV** plays a channel without sound, if there's one to show. Press **OK** while it plays to open that channel. No tile, or don't want it? That's **Settings → Apps & Live TV → Live TV → Live TV on Home**.
- **While you watch:** **OK** shows the channel overlay, **Back** opens the full guide. In the guide, hold **OK** on a channel to make it a favourite or to try another link for it.
- **Favourites from every country in one list:** **★ Favourites**, in the category menu at the top of the guide, has what you starred in all countries, in any language. A channel from another country shows that country's letters where its number would be. **My playlist** and add-on lists keep their own favourites.
- **Find a channel by name:** In the guide, open the category menu at the top and pick **Find channel**. Type part of the name: the guide then shows only those channels, within the filters you chose. Capitals, accents and spaces don't matter. **Back** or **All categories** brings the rest back.
- **Another TV app instead:** Set **Settings → Apps & Live TV → Live TV → Live TV opens → Another app…** to Nuvio, VesperTV or any IPTV app with its own guide (this also changes what a remapped **Live TV** remote button opens).
- **Your own server for the public channels:** [`tools/livetv-addon/`](../tools/livetv-addon/README.md) is a small Cloudflare Worker you can self-host for public channels, EPG guides, an overlay guide while watching, and Home tile previews. On the phone page, open **Advanced (Live TV & NextDNS)**, enter your **Live TV add-on URL** and save. **Settings → Apps & Live TV → Live TV → Install Live TV in Nuvio** adds it to Nuvio too.
- **Custom M3U playlist:** Add your M3U/M3U8 link (and a **Guide (XMLTV) link** if you have one) under **Settings → Backup & updates → Phone setup & backup → Advanced (Live TV & NextDNS) → My playlist** and tap **Save settings**. Pick **My playlist** in the country list at the top of the guide. The playlist's groups become the guide's categories, and favourites, zapping and Home tile previews work too. The link usually contains your login, so keep it private.

<details>
<summary><b>How My playlist works</b></summary>

<br>

- **More than one:** Up to three playlists. Save one and the page shows a field for the next, called **My playlist 2** and **My playlist 3** there and in Settings. In the guide they're one list, **My playlist**, with everyone's channels together: the same group in two playlists is one category, and a channel that's in two playlists shows twice. Each keeps its own guide, its own saved channels, and its own **Reload now** and **Remove from this TV**. If one stops answering, the others don't notice.
- **Links:** Supports M3U and M3U8. Leave the guide URL blank to use the `url-tvg` / `x-tvg-url` defined inside the playlist. Local network servers (Threadfin, xTeVe, Tvheadend, `192.168.x.x:port/…`) don't need `http://`. A new link in a field replaces the playlist that was there, and its guide link.
- **Live channels only:** VOD movies and series (`/movie/`, `/series/`, `.mkv`, `.avi`) are skipped. Supports up to 20,000 channels, for all your playlists together (with more, each shows its first ones and your favourites); multiple streams for the same channel appear under **Try another link**.
- **Headers:** Supports `#EXTVLCOPT:http-user-agent` / `http-referrer`, matching `#EXTINF` attributes, and Kodi-style `link|User-Agent=…&Referer=…`.
- **EPG guide:** Streams plain or gzipped XMLTV files (even hundreds of MB) once a day and keeps ~30 hours for your channels.
  - Matches on `tvg-id` first, then channel name (`One.be` also matches `One.be@HD` and `One.be@SD`). Unmatched channels show "No TV guide".
  - Interrupted downloads retry a few hours later (then the next day if they fail again).
- **Reloads:** Reloads daily, 30 minutes after a failed download, or on demand via **Settings → Apps & Live TV → Live TV → My playlist → Reload now**. If a reload fails, Settings shows why while your saved channels keep working.
- **Playback:** Uses Android's built-in player.
  - HLS (`.m3u8`) works best and automatically picks the sharpest stream variant. Non-HLS links (`.ts`, Xtream `/live/…`) go straight to the player without opening an extra connection first.
  - Guide and Home tile previews use one active connection. If your provider allows only one connection, close other players first.
  - If `.ts` streams don't play well, ask your provider for the HLS/m3u8 link format.
- **Privacy:** Playlist URLs usually contain your login. They stay in Vesper's private storage, are never logged, and only show the channel count after saving. Android cloud backup is disabled for Vesper (though full device-to-device transfers may still copy app data). Remove one anytime via **Settings → Apps & Live TV → Live TV → My playlist → Remove from this TV**; your other playlists and their favourites stay.
- Vesper doesn't bundle, recommend, or configure any playlists or providers.

</details>

<a id="stremio-compatible-add-ons"></a>

- **Stremio-compatible add-ons:** Paste a Nuvio or Stremio-compatible `manifest.json` link under **Phone setup & backup (QR) → Add-ons** and tap **Add add-on** (neither app needs to be installed). For its TV channels, pick the add-on's list in the country list at the top of the guide. For its movie and series lists, go to **Settings → Spotlight & feeds → Add-ons & lists → Lists from add-ons**. These links can contain an API key or a password, so keep them private.

<details>
<summary><b>How Stremio-compatible add-ons work</b></summary>

<br>

- **Picking lists:** Go to **Settings → Spotlight & feeds → Add-ons & lists → Lists from add-ons** (or select **Pick its lists for the Watchlist shelf** inside an add-on's menu), pick up to 10 for your profile and choose **Done**.
- **Shared across TV:** Add up to 6 add-ons TV-wide (Nuvio and Stremio-compatible links work without either app installed). `tv` catalogues go to Live TV; movie and series lists can be picked per profile for the Watchlist shelf (up to 30 cards per list). Stream-only add-ons aren't saved.
- **Channels:** Loaded page by page (up to 3,000 per list) and cached locally with the add-on's groups as categories. A refresh that fails or returns fewer channels keeps the previously saved list in place.
- **Guide & playback:** Fetches EPG data from each channel's `meta` (`videos`) for focused and nearby channels. Stream URLs fetch on tune (HTTP/HTTPS with add-on headers) and cache for 10 minutes.
- **Configured links:** Add-ons that require configuration first must be configured on their own page; paste the final `manifest.json` link from their **Install** or **Copy link** button.
- **Reloads & health:** Manifests refresh daily. Under **Settings → Spotlight & feeds → Add-ons & lists → Add-ons** you can reload or remove an add-on right away, and selecting one shows when it last worked or what failed, based on normal usage (no background checks).
- **Privacy:** Add-on links can contain an API key or password. They stay in private storage, are never logged or shown again after saving, and stay out of backups unless you opt in to include secrets. Saved Watchlist items resolve via TMDB so private add-on artwork URLs aren't written into backups.

</details>
