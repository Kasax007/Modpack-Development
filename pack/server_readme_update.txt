UPDATING A SERVER FROM AN OLDER DREAMCRAFT VERSION
--------------------------------------------------
Your world, claims, homes, quest progress and player inventories are all inside the folder "world". Keep that folder
and nothing is lost. Never skip step 1: a world that ran on the new version does not go back to an old one.

1. Stop the server with the command stop. Copy the whole server folder somewhere safe. That copy is your way back.
2. Unzip the new server pack into a NEW, empty folder.
3. Copy these from the old folder into the new one and replace what is there:
      world   server.properties   eula.txt   ops.json   whitelist.json   banned-players.json   banned-ips.json
      (also server-icon.png, start.sh and start.bat if you changed them)
4. Do NOT copy the old folders mods, config, wover-packs, libraries, versions or .fabric. The new pack brings its own.
   - Settings you changed in config: make the same change in the new file. Do not put the old file over it.
   - Mods you added yourself: put them into the new mods folder.
5. Start the new folder. The first start takes longer. When the console says "Done", look at your world.
6. Tell your players to update the modpack to the same version. With an older one they cannot join.

The three folders mods, config and wover-packs belong together. With only the new mods the server does not start and
says "Failed to load datapacks, can't proceed with server load". Put in config and wover-packs of the same version and
it starts. Do not use --safeMode as the message suggests: it leaves out everything the mods add to your world.

Only one folder, as on many rented servers? After step 1 delete the folders mods and wover-packs. Then upload mods,
config, wover-packs and fabric-server-launch.jar from the new pack over the old files. Leave everything else as it is.
Rented server with a modpack menu (for example BisectHosting): make a backup, then choose the new version there and keep
your files. Never pick an option that deletes or resets all files. Settings in config go back to the pack's.
