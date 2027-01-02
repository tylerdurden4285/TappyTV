# TappyTV

A small, free IPTV player for Android TV boxes, with a cat.

![The home screen with a channel list added](docs/home.png)<br>
<sub>Demo channels</sub>

- **Your own channel lists**: add one or several, name them, and turn each one on or off
- **Up to 30 seconds of buffer**, so a short network hiccup does not stop the picture
- **Free favorites**, search, and filters for country, quality and category
- **No account, no ads, no tracking**

TappyTV is a player. It comes without channels, and you choose which lists to add.

[Install](#install) · [Add channels](#add-channels) · [How to use it](#how-to-use-it) · [Remote buttons](#remote-buttons) · [Problems](#problems) · [Privacy](#privacy) · [Build](#build) · [FAQ](#faq)

## Install
You need a TV box with Android 8 or newer.

**On the TV, no computer needed**

1. Install the free **Downloader** app from the TV's app store.
2. In it, open `github.com/tylerdurden4285/TappyTV/releases` and choose the TappyTV APK.
3. If the TV asks, allow Downloader to install apps, then press **Install**.

**From a USB stick:** copy the APK to the stick, plug it into the TV and open it with a file manager app.

**With `adb`:** `adb install TappyTV-1.5.2.apk`

Then open TappyTV from the TV's app list and [add a channel list](#add-channels).

## Add channels
TappyTV plays M3U channel lists, the common format for IPTV.

1. Press OK on **Add a channel list**. Later, the small cog beside the TappyTV name opens the same page.
2. Choose **Add a list** and type its address. You can leave out `https://`.
3. Give it a name you will recognise, then press **Save**.
4. Press Back to see the channels. A large list can take up to a minute.

![The channel lists page](docs/lists.png)<br>
<sub>Demo channels</sub>

On that page, OK turns a list on or off, and **All lists** does the same for all of them. Hold OK on a list to change or remove it.

Typing with a remote is slow. The Google TV app on a phone can act as the TV's keyboard.

### Which list should I use?
Use lists you have the right to watch where you live. Your TV or internet provider may give you one.

If you are new to this, [iptv-org](https://github.com/iptv-org/iptv) is a well-known community list of publicly available streams. It is a separate project with no link to TappyTV. Please read its page first, including its legal section, and decide if it suits you. Its address is:

    https://iptv-org.github.io/iptv/index.m3u

## How to use it

### Watch a channel
Pick a category on the left, press ▶ to reach the channels, and press OK. While watching, ▲ and ▼ change the channel, and ◀ opens the channel list.

![The bar over the video](docs/watching.jpg)<br>
<sub>Demo channels</sub>

The bar shows the picture quality and how many seconds are buffered.

### Save a favorite
Hold OK on a channel. Hold OK again to remove it.

### Find a channel by name
Choose **Search** on the left, press OK, and type.

### See one country only
1. Open **All channels**, or any category.
2. Choose **All countries** at the top right.
3. Type a few letters, then pick the country.

![Searching for a country](docs/country.png)<br>
<sub>Demo channels</sub>

The counts on the left now cover that country only. The filter stays until you press **Clear**.

![Only Japanese channels](docs/filtered.png)<br>
<sub>Demo channels</sub>

### See what is on now
Channels with TV guide data show "Now:" and the show's name. This works when your list names a TV guide.

## Remote buttons
| Button | In the lists | While watching |
|---|---|---|
| OK | Play | Show or hide the bar |
| Hold OK | Add or remove a favorite | Add or remove a favorite |
| ▲ ▼ | Move | Change channel |
| ◀ | Go to the menu | Open the channel list |
| Back | Top of the list, then menu, then Favorites, then leave | Return to the list |

## Problems
| What you see | What to do |
|---|---|
| The picture stops often | The source is sending too slowly. Try another channel, or another copy of the same one. |
| "This channel looks locked to…" | The channel only answers in that country. Use a VPN for that country or try another channel. |
| "This channel is not answering" | Press OK to try again. Many public channels come and go. |
| A channel disappeared | It failed on three separate days and moved to **Not answering** at the bottom of the menu. It returns when it answers again. |
| "No channels loaded" | Check the internet connection, then press **Try again**. |
| "Did not load" beside a list | Hold OK on the list and check its address. Some lists need `http://` typed first. |
| "Too big for a TV" beside a list | The list is over 24 MB. Ask its provider for a smaller one. |

## Privacy
TappyTV sends nothing about you to its makers. It does connect to other servers, and each one sees your IP address:

| Server | When |
|---|---|
| The address of each channel list you turned on | Twice a day, and again after a failed try |
| The TV guides named in a list (up to 5) | Once a day, and again after a failed try |
| Channel logo hosts | When a logo is on screen |
| The channel you play | While you watch |
| Public channels in your lists (addresses ending in `.m3u8`) | About once a week, to check that each still answers |

The weekly check asks for small text files, never video. It runs in short turns while the TV is awake, pauses while anything plays, and never contacts devices on your home network. Lists from the internet cannot send the app to your home devices for guides or logos either. Only a list that is itself on your home network can do that. It leaves out lists whose address holds a username, password or token. Your lists and their addresses stay on the TV, and in your own Android backup if that is on. To build without the weekly check, remove `Checker.schedule(this);` from `MainActivity.java`.

## Build
You need JDK 17 and the Android SDK (platform 36).

    ./gradlew testReleaseUnitTest assembleRelease

The app lands in `app/build/outputs/apk/release/`, signed with your debug key.

| To change | Edit |
|---|---|
| A starting list for your own TV | Add `starter.url` and `starter.name` to `local.properties`, then build with `-Plocal`. This build uses the debug key. |
| The signing key | Add `signing.file=<path>` to `local.properties`. That file needs `storeFile`, `storePassword`, `keyAlias` and `keyPassword`. |
| The icon and cat poses | The pictures in `art/`, then run `python3 make-art.py` (needs Pillow) |

## FAQ

**Is TappyTV free?**<br>
Yes. There is no paid version, no trial and no ads. The code is open, so anyone can read or change it.

**Does it come with channels?**<br>
No. You add the channel lists you want. The [guide](#add-channels) shows how.

**Is it legal?**<br>
TappyTV is a player, like a web browser for TV streams. What you may watch depends on the list you add and the rules where you live. Please use lists you have the right to watch.

**Can I add more than one list?**<br>
Yes. Give each list a name, and turn on all of them or only a few. A stream that is in two lists shows once.

**Why does a channel say it is locked to a country?**<br>
Its owner only shows it there. Please use a VPN for that country or try another channel.

**Why does a channel stop, or not play at all?**<br>
Most often the channel's own server is slow or has gone away. TappyTV keeps up to 30 seconds ready, which covers short gaps. It cannot speed up a server that sends too slowly. Try another channel, or another copy of the same one.

**How much internet data does it use?**<br>
It depends on the channel. A 1080p channel often uses about 2 to 3 GB an hour. The weekly channel check is small, because it reads short text files and never video.

**Will the weekly check slow my TV down?**<br>
It is built not to. It looks at a few channels at a time in the background, and it pauses while anything is playing.

**Can it record, or show a full TV guide?**<br>
No. It shows what is on now for the channels that have guide data, and nothing more. Small is the point.

**Does it work on a Fire TV, a phone or a tablet?**<br>
It is made for Android TV and a remote control. It has not been tried on a Fire TV. It can be installed on a phone, but it was not designed for touch.

**Why does my TV warn me about installing it?**<br>
Android warns about every app that does not come from its own store. Download TappyTV only from this project's GitHub page.

**How do I update it?**<br>
TappyTV does not update itself. Download the new APK and install it over the old one. Your lists and favorites stay. Version 1.4.0 had no lists of its own, so add one after updating from it.

**How do I remove it?**<br>
Uninstall it like any other app, in the TV's settings. Your lists and favorites are removed with it.

**A channel is missing or wrong. Who do I tell?**<br>
Tell the people who look after that list. For a problem with the app itself, [open an issue here](https://github.com/tylerdurden4285/TappyTV/issues).

## License
Copyright (C) 2027 tylerdurden4285. The code is under the [GNU General Public License v3.0](LICENSE) and comes with no warranty. The app includes the FFmpeg decoder built by [Jellyfin](https://github.com/jellyfin/jellyfin-androidx-media/tree/v1.9.0%2B1), also GPL-3.0, and [its source code is here](https://github.com/tylerdurden4285/TappyTV/releases/download/v1.5.0/ffmpeg-decoder-1.9.0%2B1-source.tar.xz). The other libraries and their licenses are in [THIRD_PARTY_NOTICES.txt](licenses/THIRD_PARTY_NOTICES.txt).

Tappy the cat (`art/` and the pictures made from it) is not covered by the GPL. Please use your own mascot in a changed version.

TappyTV hosts no video, comes with no channels, and is not affiliated with any channel list. The channels in the screenshots are made up. The video in them is [Big Buck Bunny](https://peach.blender.org), (c) 2008 Blender Foundation, [CC BY 3.0](https://creativecommons.org/licenses/by/3.0/).
