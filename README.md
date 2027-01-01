# ✅ Notion Tick

**Today's items from a Notion tracker, on the Android home screen, ticked with one tap.**

The list is read from the day's row in a Notion database, and every tick is written back to that same row. No server sits in the middle and the app does not need to be open.

**Not building it yourself? [Download the latest APK](https://github.com/muhammed-a-coder/Notion-Tick/releases/latest).**

---

## ⚡ Quick Start

On the phone:

1. Open the release link above and download `NotionTick.apk`.
2. Tap the downloaded file. The first time, Android asks whether this app may install apps: allow it, then tap **Install**.
3. Open **Notion Tick** and follow the three steps on the screen: make a Notion integration, paste its secret, pick the tracker.
4. Long press an empty spot on the home screen, tap **Widgets**, find **Notion Tick**, and drag it out.

From then on the widget keeps itself up to date, including after a restart.

---

## 🧭 What It Does

1. **Shows today, not the month.** It finds the row of the database whose `Day` title is today's date number and renders only that row. Nothing to scroll, nothing to configure per day.
2. **One tap ticks it in Notion.** The row flips on the widget immediately and the tick is written to the Notion page in the same second if there is signal. Tap again to untick.
3. **Keeps ticks that have not landed.** A tick made with no connection goes into a queue on the phone, retries with backoff, and survives a restart. Until Notion accepts it, the phone's version wins, so the tick never flips back or disappears.
4. **Survives a restart and never needs the app.** A periodic job refreshes the widget every 15 minutes, on phone restart, when the widget is added, and when the header is tapped. The app itself can stay closed forever.
5. **Carries a note.** One short line under the items, read from the same Notion page. It is one line with a two line cap and an ellipsis, so a long note can never push the items off the widget. No note that day means no note row at all.
6. **Takes one-off items.** Any to-do block in the day's page shows up under the habit rows and is tickable the same way.
7. **Keeps the phone's copy when it is offline.** The widget draws from the last good copy, then updates when the next sync lands.

---

## ⚙️ Setup, in detail

### The integration

The app talks to Notion with **your own** integration, not with anyone else's key.

1. Open `notion.so/my-integrations` in any browser and sign in.
2. Tap **New integration**, name it anything (`Notion Tick`), pick your workspace, save.
3. Copy the secret it shows, it starts with `ntn_`.

### Sharing the database

An integration only sees pages that were shared with it, which is also why a leaked secret is not a leaked workspace.

Open your tracker database in Notion, tap the three dots in the top right, tap **Connections**, and add the integration you just made.

### Picking the tracker

In the app, paste the secret and tap **Connect**. It lists the databases the integration can see. Pick yours, then check the name on the confirm screen before you tap **Connect** there: if you keep more than one month side by side, pick the current month, not last month. The app only reads the row whose `Day` title is today's date number, so the wrong month means ticks land on the wrong page.

If the list is empty, the sharing step above did not land.

You can also paste the database link in the second field instead of picking from the list.

### Where the widget gets its items

| What you write in the day's Notion page | What the widget does |
| --- | --- |
| A checkbox column in the database | A habit row. The six habit columns come first in their usual order, any other checkbox column goes under them. |
| A to-do block in the day's page body | An extra row under the habits, in page order, tickable. |
| A quote block in the day's page body (a line starting with `>` when written through the API) | The note line under the rows. The first quote block wins. |
| A number column such as `Sleep` or `Mood` | Nothing. Numbers are not tickable, they stay in Notion. |

---

## 🛠 Build It Yourself

You need a JDK 17, `python3`, and two pieces of the Android SDK: build-tools (`aapt2`, `d8`, `zipalign`, `apksigner`) and a platform with `android.jar`. No Gradle and no Android Studio.

```bash
git clone https://github.com/muhammed-a-coder/Notion-Tick.git
cd Notion-Tick
ANDROID_HOME=/path/to/sdk ./build.sh
```

`build.sh` expects `$ANDROID_HOME/bt/<version>/` with build-tools and `$ANDROID_HOME/plat/<version>/android.jar`. It writes `out/NotionTick-unsigned.apk`, which will not install, because an unsigned APK cannot.

To sign it, point the build at a keystore you own:

```bash
KEYSTORE=/path/to/notiontick.jks KS_PASS=... KEY_ALIAS=notiontick KEY_PASS=... ./build.sh
```

The GitHub Actions workflow builds the unsigned APK on every push, so a broken build shows up red. It never signs anything.

---

## 🔒 Security and Limits

**Your secret stays on the phone.** The Notion secret is encrypted with an AES-256 key that is generated inside the Android Keystore and cannot be read out of it. It is not in the APK, not in this repo, and no server of ours ever sees it. Revoke it in Notion at any time and the app stops working.

**There is no backend.** The phone calls `api.notion.com` directly, with your secret, over HTTPS. That is the whole architecture. It is also why the widget works with the laptop off: nothing on a computer is in the path.

**The tick reaches the log when the log reads it.** A tick lands in Notion within seconds and that is the handoff: whoever keeps your day log reads it the next time they read the tracker. There is no instant notification on the other side, because that would need a server holding your credential, which this app deliberately does not have.

**Fifteen minutes is the floor.** Android will not run background work more often than that, so the pull side can be up to 15 minutes behind. The push side (your tick going out) happens right away, and tapping the header forces a refresh.

**Home screen only.** Android does not reliably allow third party lock screen widgets, so this one is built for the home screen. If your launcher happens to show it on the lock screen, fine, but that is not something this app can promise.

**Updates only from this repo's releases page.** Android will only install an update over this app if it is signed with the same key. That key is deliberately **not** in this repo: a published sideload key would let anyone sign an APK that your phone would accept as an update. The key is held privately by the person who publishes releases. If it is ever lost, uninstall the app and install the new one; do not accept an update from anywhere except this repository's releases page.

---

## 📄 License

MIT with Attribution. See [LICENSE](LICENSE). Credit [muhammed-a-coder](https://github.com/muhammed-a-coder) if you reuse any of it.
