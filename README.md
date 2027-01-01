# The Phone Mod

A working phone for Minecraft (Fabric, and NeoForge on 1.21.1): calls, FaceTime, messages, camera, Safari, YouTube, music, games and more.
Runs on 26.4, 26.3, 26.2, 1.21.11 and 1.21.1. By kagaries, nickklips, reking and javadawg.

## Building
Needs JDK 25. `gradlew :26.3:build`, or `gradlew release` for all versions and the relay (output in `release/`).

- `src/main`: shared code, `src/mc*`: code per Minecraft version
- `src/relay`, `src/paper`: relay and its Paper plugin, on top of `libs/relay/relay-base.jar`
- Google sign-in needs `src/main/resources/thephonemod-google.properties` with `desktop.id`, `desktop.secret`, `device.id`
  and `device.secret`. `twitch.id` and `spotify.id` are optional. It isn't in this repository.

## Downloads
| Your Minecraft | File |
|---|---|
| 26.4 | `the-phone-mod-1.5.0+26.4.jar` |
| 26.3 | `the-phone-mod-1.5.0+26.3.jar` |
| 26.2 | `the-phone-mod-1.5.0+26.2.jar` |
| 1.21.11 | `the-phone-mod-1.5.0+1.21.11.jar` |
| 1.21.1 (NeoForge, no Fabric API needed) | `the-phone-mod-1.5.0+1.21.1-neoforge.jar` |

Players on different versions can text, call and FaceTime each other, as long as they use the same relay.
Joining a friend's server from Share still needs the same Minecraft version, like always in Minecraft.

## Changes in 1.5.0
- Snap: a new app with its own friends list. Add friends from your contacts or by username, they have to accept first
- Send photos, videos and messages in Snap, with filters on the camera. They're gone 24 hours after they're opened. Both
  phones and the relay need this update for that
- Phone in Hand is set to Always from the start. If you already had the mod, your own setting stays
- The camera keeps working while the phone is only in your hand
- Fix for chunks disappearing with Sodium while the camera or a FaceTime call is on (26.2 and newer)

## Changes in 1.4.1
- Discord calls: fix for the other person's camera staying black in one on one calls
- Spotify: if your account isn't on the app's list yet, Music says so and has a Check again button. Once it's added it
  starts working without signing in again
- One volume for music, videos and websites: Settings > Sounds. It goes quieter than before, stays where you put it, works
  in Safari too, and follows Minecraft's Master volume
- Fix for the phone's screen staying black when another mod or client replaces the game's HUD
- Code cleaned up

## Changes in 1.4.0
- Minecraft 26.4 version
- New games: Pool, Jaywalker, Blackjack and Poker. Blackjack and Poker can be played for your phone coins, and Pool also
  against a friend
- Mine videos are posted in up to 1080p at 60 fps, up to 60 seconds. Both phones and the relay need this update for that;
  older phones don't see those videos
- KreekCraft announcer pack
- Only people you've added can call you, and contact requests have a Deny button. Settings can turn calls from anyone back on
- Safari opens more sites: sign-in and payment pages that need a second window, embedded pages, and it tells you why when a
  video can't play. Card details are never kept or sent to the relay. Copy protected video (Netflix, Spotify's own web player)
  needs your normal browser
- Spotify: sign-in fixed, and clearer messages when it needs Premium or an open device. The Spotify account has to be on the
  app's list while Spotify keeps it in development mode
- Discord app with your Minecraft camera in calls. It's being tried out, so only players who were given access see it
- A phone in someone else's hand shows up again
- FaceTime no longer closes the game for some players
- Works beside Flashback
- Creator head charms, a slimmer top bar in websites, and full screen stays on
- BlockCast is gone. Videos are in the YouTube app and Safari
- Relay 1.1.6 is needed for HD Mine videos, Discord access and turning on calls from anyone. Everything else works with 1.1.5

## Changes in 1.3.2
- Announcer Packs in the Style app: PatrickTheLol and reking call out your calls, texts, game invites and updates, and reking
  also your wins and losses against other players. They're free, and replace the ringtone and text sound while they're on
- Two new charms: a pig head and PatrickTheLol's head
- The mini player you see during FaceTime can be turned off, resized and moved to another corner, and can show you too
- More FaceTime settings: small view, start with camera, start muted, and what to do on slow internet
- Sharper FaceTime and clearer voices
- Linux: opening Safari or YouTube shouldn't close the game anymore. The browser runs next to the game now
- Relay 1.1.5 is needed for the sharpest 4K calls

## Changes in 1.3.1
- Clicking, dragging and holding work again in all the games
- Sliders in Settings and the YouTube bar follow your mouse again

## Changes in 1.3.0
- New versions of the games, with new graphics and sounds
- FaceTime and recordings in up to 4K. How sharp and smooth it gets depends on your graphics card and connection, and both
  players need 1.3.0. Pick the quality in Settings
- Recordings can be 10 minutes long and are saved as MP4. Mine and messages take the first 60 seconds
- Bet your phone coins on your own games. Coins only, nothing real, and there's a limit on what you can win in a day
- Turn the phone sideways inside apps and websites with R. Home and the lock screen stay upright
- See what's on the phone of players near you. Messages, notes, calls, settings, sign-ins and anything being typed are never
  shown. Both sides can be turned off in Settings
- The phone in another player's hand is bigger
- The selfie camera shows more of what's around you, and the distance can be changed
- The creators have a gold name with a crown, and can delete posts and remove players from The Phone Mod
- Some clients showed a wrong first letter in titles, that's fixed
- Relay 1.1.4 is needed for screens nearby and 60 fps calls

## Changes in 1.2.6
- The phone connects by itself when the game starts. Before, it asked for your account too early and then waited 2 minutes
- Works together with No Chat Reports
- Save & reconnect no longer forgets the key of your own relay
- Clearer messages when signing in doesn't work
- New Discord link, icon and license

## Changes in 1.2.5
- GIFs: searching for the same word again works after you close the GIF screen
- The Google and Twitch sign-in code fits on the phone
- Twitch and Spotify sign-in no longer depend on the relay's settings, if their ids are in the build
- Relay 1.1.3 can take over another relay's data, see below

## Changes in 1.2.4
- The relay was reinstalled and has a new key. Older versions won't connect until they have this one.
- 1.2.1 and newer can update from the phone: put `162.141.166.231:25584` in Settings > Account & relay, tap Save & reconnect and
  trust the key `0322 8A21 F561 8FE9`. Restart Minecraft once 1.2.4 is downloaded.
- 1.2.0 and older have to install it by hand
- Contacts, groups, blocked players and special items come along from the phone
- Relay 1.1.2 is needed for the special items

## Changes in 1.2.3
- Code cleaned up, the phone itself works the same
- Relay unchanged, 1.1.1 works with this version

## Changes in 1.2.2
- Everything inside the mod is called The Phone Mod now, PhoneLink's name is gone from the code
- Contacts, coins, settings and changed keys stay as they are
- Relay unchanged, 1.1.1 works with this version

## Changes in 1.2.1
- Updates are signed with a new key. Install 1.2.1 by hand once, later updates come through the relay.
- NeoForge 1.21.1 version

## Changes in 1.2.0
- New Safari app on the home screen, replaces the browser in BlockCast. Old bookmarks are moved over.
- Tabs, private tabs, bookmarks, reading list, history, Reader, Find on Page, text size and desktop sites
- Uploads, downloads, logins, microphone and full screen video
- "Full Screen" in the page menu uses the whole game window
- Not supported: H.264-only videos (some on X, TikTok and Instagram) and running next to MCEF
- Relay unchanged, 1.1.1 works with this version

## Changes in 1.1.1
- Calls survive slow connections: video quality adapts, voice has priority, and dropped calls reconnect for up to a minute
- Fixed the HUD flashing in some clients while the camera was open
- New setting: Phone in hand > Hand on phone (Fades, See-through, Solid, Hidden)
- Default relay is now `ash-4.vipservers.host:25584`, phones on the old one move over by themselves

## Video
The first time you use the camera or FaceTime, the phone downloads FFmpeg (LGPL, the bytedeco build on Maven Central, about
33 MB on Windows) into `the-phone-mod-video` in your Minecraft folder. Until it's there, video works in the old quality.

## Install
1. Close Minecraft.
2. In your profile's `mods` folder, take out `phonelink-*.jar`, `pixelphone-*.jar` and any older `the-phone-mod-*.jar`.
   The Phone Mod replaces them and won't start beside PhoneLink or PixelPhone.
3. Put in the one file for your Minecraft version. Fabric API for that version is needed too.

In the same profile your PhoneLink data is there from the first start. It is copied from `config/phonelink` to
`config/the-phone-mod`, and the old folder stays as it was. For another profile or launcher, or for PixelPhone:
**Settings > Bring over data**. You can also drop a Minecraft folder on the window while the phone is open.
Sign-ins (Google, Spotify and so on) are not brought over from another profile or launcher.

## Relay on a Paper server
This is how it runs on Budget Creeper. `ThePhoneModRelay-Paper-1.1.6.jar` goes in the server's `plugins` folder. It needs a
free port of its own, set in `plugins/ThePhoneModRelay/config.yml`; phones use `the server's address:that port`.
- The first start takes over what `plugins/PixelPhoneRelay` holds: names, contacts, blocks, groups, coins, notes, places
  and posts. That folder is only read. Take PixelPhone's relay plugin out, or rename it to `.jar.disabled`.
- To add another relay's data, put its files in `plugins/ThePhoneModRelay/old-relay` (without its key) and start the plugin.
  Players, contacts, groups, messages, blog, Mine, coins and special items are added; what this relay already has stays.
- GIFs, YouTube without an account and the photo check need keys in `phonelink-services.properties`. After changing it, run
  `phonerelay services reload`.
- `phonerelay status` in the console shows whether it's running, `phonerelay players` who is registered.
- Keep `plugins/ThePhoneModRelay/phonelink-relay.key` private and keep a copy of it. The key is how phones know it's really
  your relay, and it's built into the mod: if it's lost, everyone needs a new version of the mod.

- On the official relay kagaries, nickklips and reking are always admins. On any other relay the owner picks them with
  `phonerelay admin add <player>`.

## Standalone relay
`the-phone-mod-relay.jar` is the same relay without a Minecraft server. It needs Java 17 or newer and serves all
Minecraft versions. To take the place of a PhoneLink relay:
1. Stop the old relay and make a copy of its folder.
2. Put `the-phone-mod-relay.jar` in **the same folder** as the old one. `phonelink-relay.dat`, `phonelink-relay.key` and
   `phonelink-services.properties` have to stay there.
3. Start it the way you did before, with the new file name, or use `start-relay.bat` (Windows) / `start-relay.sh` (Linux, Mac).

PhoneLink players can keep using it alongside The Phone Mod players.

## Releasing an update
1. Raise `mod_version` in `gradle.properties`, for example to `1.4.1`. The Minecraft version is added by itself.
2. Build and sign every version with the private release key, which isn't in this repository:
   `gradlew release "-Pkey=C:/path/to/the-phone-mod-release.key"`
3. Copy the `.jar` files from `release/updates`, each with its `.sig`, to `plugins/ThePhoneModRelay/updates` on the server.
   If there is a `release-key.txt` in it, leave it there. Older relays read the key from it.
   Phones that are online hear about it within seconds, and each one only gets the file for its own Minecraft version.

Never share `the-phone-mod-release.key`, and keep a copy of it somewhere else. Anyone who has it can send updates to
every phone. Without it, the next version has to be handed out by hand again. The public half is
in the code (`Proto.RELEASE_KEY` and `RelayActivities.UPDATE_KEY`) and is safe to share.

Phones on 1.2.0 and older don't know this key and ignore the updates.

The first step from PhoneLink to The Phone Mod is also by hand: it's a different mod, and PhoneLink 2.3.2 throws away
the updates it downloads (fixed in The Phone Mod).
