# Moving your library from AntennaPod to AntennaPod Personal

The fork installs next to official AntennaPod and starts empty. A database import brings over subscriptions, episodes, playback positions, history, queue, favorites and download records. Every episode that was downloaded in official AntennaPod becomes Saved, whether or not its audio comes along.

## Before you start

Import your real library only into a release build signed with your personal key (see BUILD.md). Test builds (`...-test.apk`, label "AntennaPod Personal Debug") use a throwaway key and cannot be updated in place, so an import there has to be repeated later.

Official AntennaPod is not changed by any of these steps.

## Steps

1. In official AntennaPod, open Settings > Backup & restore > Database export, and save the file, for example in Downloads.
2. In AntennaPod Personal, open Settings > Backup & restore > Database import, confirm, and pick that file.
3. Tap OK when it asks to restart.

App settings (such as playback speed, download rules and sync accounts) are not in the database and need setting again in AntennaPod Personal.

The first time the imported database opens, the fork records which episodes were downloaded (file path, date and size) and adds them all to Saved. It happens once, before anything else reads the database.

## Audio files

Audio does not come along. Official AntennaPod keeps it in its private app storage, which other apps cannot read. Saved episodes stream until you download them again; nothing is downloaded automatically.

A guided audio import and a migration report are planned for Milestone 4. The original file paths are already recorded for them.

## Going back

A database exported from AntennaPod Personal can be imported into official AntennaPod. Official AntennaPod ignores the Saved information.
