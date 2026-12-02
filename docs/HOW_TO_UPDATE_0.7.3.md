# Updating RBSB-Weather for Android from 0.7.2 to 0.7.3

Created By Shane BlackbuRn

Your settings, saved places and widgets are kept. There's nothing to uninstall and no cable
commands.

## What the file names mean

| File | Can you install it? |
|---|---|
| `NOT-INSTALLABLE_needs-signing_…apk` | **No.** These are the raw builds. Your phone refuses them ("package conflicts"). Step 2 turns them into the files below. |
| `READY-TO-INSTALL_RBSB-Weather-Android_0.7.3.apk` | **Yes.** Made by step 2. This is the one to install. |
| `ROLLBACK-ONLY-IF-NEEDED_RBSB-Weather-Android_0.7.2.1.apk` | Only if 0.7.3 has a problem (see the end). Made by step 2. |
| `sign-0.7.3-rc.sh`, `sign-candidate.sh`, `rbsb-test.keystore` | The signing tools. Leave them in the folder. |

## Step 1: put the files in one folder (Linux Mint)

1. Make a folder, for example **Downloads → RBSB-0.7.3**.
2. Put all six downloaded files in it:
   - `sign-0.7.3-rc.sh`
   - `sign-candidate.sh`
   - `rbsb-test.keystore`
   - `NOT-INSTALLABLE_needs-signing_0.7.3.apk`
   - `NOT-INSTALLABLE_needs-signing_0.7.2.1-rollback.apk`
   - this guide

## Step 2: sign (one command, your release key's password once)

1. In the file manager, open the folder, right-click an empty space and choose **Open in Terminal**.
2. Type this and press Enter:

       bash sign-0.7.3-rc.sh

3. If it asks for your **Linux password**, it is installing the signing tool (`apksigner`), only the
   first time.
4. When it asks **"Password for your release key"**, type the password of your release key. Nothing
   shows while you type. It isn't saved anywhere.
   - It uses your key at `~/rbsb-release-key/rbsb-release.p12`. If the key is somewhere else, it
     asks you for the path: drag the file into the terminal and press Enter.
5. Wait about a minute. It must end with:

       Done. Both are signed with your release key and checked.

   And twice, once for each file:

       SIGNER OK: release certificate 02f6fc5fb6aed7bc036d51bb95f05de73d3ba7571f5b9665711efbb5dc7a2a60

If it says **Stopped**, don't install anything. Copy the message to Claude.

It signs the rollback first. So a READY-TO-INSTALL file only appears once your way back is also
ready.

## Step 3: copy to your phone

Copy **`READY-TO-INSTALL_RBSB-Weather-Android_0.7.3.apk`** to the phone in whichever way you prefer:

- a USB cable into the phone's **Download** folder;
- Google Drive;
- emailing it to yourself.

Keep the ROLLBACK file on the computer.

## Step 4: install on the phone

1. Open **Files** (or **My Files**) → **Download**, and tap
   `READY-TO-INSTALL_RBSB-Weather-Android_0.7.3.apk`.
2. Tap **Update**. If Play Protect warns you, choose to install anyway, as with 0.7.2.
3. **Don't uninstall 0.7.2 first, ever.** That's the only thing that would delete your data.

## Step 5: check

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
