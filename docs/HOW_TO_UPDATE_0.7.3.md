# Updating RBSB-Weather for Android from 0.7.2 to 0.7.3

Created By Shane BlackbuRn

Your settings, saved places and widgets are kept. There's nothing to uninstall and no cable
commands.

## The files (download all eight into one folder)

| File | What it's for |
|---|---|
| `NOT-INSTALLABLE_needs-signing_0.7.3.apk` | 0.7.3, **not installable yet.** Your phone refuses it ("package conflicts"). Step 3 signs it. |
| `NOT-INSTALLABLE_needs-signing_0.7.2.1-rollback.apk` | The rollback, **not installable yet.** Step 3 signs it too. |
| `sign-0.7.3-rc.sh` | **The one command you run** (step 3). |
| `sign-candidate.sh` | Used by `sign-0.7.3-rc.sh`. Leave it in the folder. |
| `rbsb-test.keystore` | The public test key (the same as in the repository). Needed for the hand-over to your key. Leave it in the folder. |
| `SHA256SUMS.txt` | Checksums of the files above, for step 2. |
| `HOW-TO-UPDATE-TO-0.7.3.md` | This guide. |
| `TEST-REPORT_0.7.3.md` | The final test report. |

Step 3 makes two new files:

| File | What it's for |
|---|---|
| `READY-TO-INSTALL_RBSB-Weather-Android_0.7.3.apk` | **The one to install** on your phone. |
| `ROLLBACK-ONLY-IF-NEEDED_RBSB-Weather-Android_0.7.2.1.apk` | Keep it on the computer. Only needed if 0.7.3 has a problem. |

## Step 1: one folder

Make a folder, for example **Downloads → RBSB-0.7.3**, and download all eight files into it. There's
nothing to extract.

## Step 2: check the downloads

In the file manager, open the folder, right-click an empty space and choose **Open in Terminal**.
Type:

    sha256sum -c SHA256SUMS.txt

Every line must end with **OK**. If any says FAILED, download that file again.

## Step 3: sign (one command, your release key's password once)

1. In the same terminal, type this and press Enter:

       bash sign-0.7.3-rc.sh

2. If it asks for your **Linux password**, it is installing the signing tool (`apksigner`), only the
   first time.
3. When it asks **"Password for your release key"**, type the password of your release key. Nothing
   shows while you type. It isn't saved anywhere.
   - It uses your key at `~/rbsb-release-key/rbsb-release.p12`. If the key is somewhere else, it
     asks you for the path: drag the file into the terminal and press Enter.
4. Wait about a minute. It must end with:

       Done. Both are signed with your release key and checked.

   And twice, once for each file:

       SIGNER OK: release certificate 02f6fc5fb6aed7bc036d51bb95f05de73d3ba7571f5b9665711efbb5dc7a2a60

If it says **Stopped**, don't install anything. Copy the message to Claude.

It signs the rollback first. So a READY-TO-INSTALL file only appears once your way back is also
ready.

## Step 4: copy to your phone

Copy **`READY-TO-INSTALL_RBSB-Weather-Android_0.7.3.apk`** to the phone in whichever way you prefer:

- a USB cable into the phone's **Download** folder;
- Google Drive;
- emailing it to yourself.

Keep the ROLLBACK file on the computer.

## Step 5: install on the phone

1. Open **Files** (or **My Files**) → **Download**, and tap
   `READY-TO-INSTALL_RBSB-Weather-Android_0.7.3.apk`.
2. Tap **Update**. If Play Protect warns you, choose to install anyway, as with 0.7.2.
3. **Don't uninstall 0.7.2 first, ever.** That's the only thing that would delete your data.

## Step 6: check

1. Menu → About shows **0.7.3**.
2. Your places, My location and settings are all there.
3. Your widget is still on the home screen, updates, and opens the app.
4. In the morning, the Sun is low on the **right** and moves left through the day. The Moon's lit side faces the Sun.

## Only if 0.7.3 has a problem: roll back

1. Copy **`ROLLBACK-ONLY-IF-NEEDED_RBSB-Weather-Android_0.7.2.1.apk`** to the phone.
2. Tap it, then **Update**. Don't uninstall.
3. About shows **0.7.2.1**. That's the 0.7.2 app exactly, with your places, settings and widget.

## What stays the same

- The app's package name.
- Your signing identity: your key, with the test key's hand-over, exactly as in 0.7.2.
- The GitHub release workflow and the `release` environment are unchanged. Your key isn't uploaded
  anywhere. Nothing is merged or published by these steps.
