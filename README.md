# ChunkBot

**[Türkçe rehber](README.tr.md)** · [Download the plugin](https://github.com/vacb1r/ChunkBot/releases/latest) · [Configuration](src/main/resources/config.yml)

Place an AFK bot at a farm, equip it and set a stop timer from a Minecraft inventory. ChunkBot runs on **Paper 26.2** with **Java 25**. Players can join with an unmodified client.

![Luna, Atlas and Orion in a storage room on Paper 26.2](docs/screenshots/hero.png)

## Your first bot

1. Stand where the bot should stay and face the direction it should look.
2. Run `/bot create Atlas`. Use the chest to equip armor, fill either hand or stock the 27-slot bag. Closing the inventory saves the equipment.
3. Click the clock to cycle through 30 minutes, 1, 2, 4 or 8 hours. Right-click it to remove the timer.
4. Open `/bot` to see your bots. Left-click a head to edit it or right-click to start or stop the bot. The emerald block creates a bot with an automatic name on left-click or prompts for a name on right-click. Type `cancel` to exit the prompt.

Each player sees menus, messages and Tab suggestions in their own Minecraft language. Turkish clients use Turkish. All other clients and the server console use English. Reopen the menu after changing languages. Commands in either language work at any time.

## In game

| Bot list | Settings and behavior |
| --- | --- |
| [![Bot list](docs/screenshots/en-list.png)](docs/screenshots/en-list.png) | [![Atlas and the look-at-players setting](docs/screenshots/en-settings.png)](docs/screenshots/en-settings.png) |
| **Equipment and bag** | **Stop timer** |
| [![Hands, armor and 27 bag slots](docs/screenshots/en-equipment.png)](docs/screenshots/en-equipment.png) | [![Timer options](docs/screenshots/en-timer.png)](docs/screenshots/en-timer.png) |

Use the settings menu to adjust attack and item use intervals, item pickup, mob targeting, invisibility and whether a bot looks at nearby players. Active bots can return after a server restart.

## Installation and upgrades

1. Stop the server. Back up `plugins/ChunkBot/`, including `bots.yml` and `config.yml`, before upgrading.
2. Remove the previous ChunkBot JAR from `plugins/` and copy [the release JAR](https://github.com/vacb1r/ChunkBot/releases/latest) there. Keep one copy. An older build may be named `ChunkBot-1.0.0.jar`.
3. Start Paper, review `plugins/ChunkBot/config.yml` before admitting players, then run `bot reload` in the console after editing. Check the limits again when migrating from config version 1.
4. Run `/bot help` in game. This plugin uses Minecraft server internals and was tested on **Paper 26.2 build 135**. Check compatibility before changing server versions.

> [!IMPORTANT]
> Active bots occupy player slots. Keep `limits.max-active-total` below `max-players` and reserve enough seats for real players. If the server fills up after a restart, run `bot stopall` in the server console. Set `lifecycle.restore-active-on-startup` to `false` to disable automatic restoration.

### Access and limits

| Setting | Default | Effect |
| --- | --- | --- |
| `chunkbot.use` | Everyone | Use the bot commands |
| `chunkbot.admin` | Operators | Manage all bots, teleport, reload and bypass limits |
| `permissions.op-only` | `false` | Set to `true` to restrict commands to operators and admins |
| `permissions.shared-control` | `true` | Players can manage one another's bots, take equipment and delete bots. Set this to `false` on public servers. |
| `permissions.allow-teleport-for-all` | `false` | Teleporting to bots is restricted to operators and admins by default |
| `limits.max-active-total` | `-1` | Total active bots, unlimited by default |
| `limits.max-saved-per-player` | `-1` | Saved bots per player, unlimited by default |

## Commands

`/chunkbot`, `/afknpc` and `/npcbot` are aliases for `/bot`. Replace `Atlas` with your bot's name. Skin lookups use Mojang's profile services.

| Command | Action |
| --- | --- |
| `/bot` · `/bot help` | Open the list or show help |
| `/bot create [name] [skin]` | Spawn a bot at your location |
| `/bot edit Atlas` · `/bot Atlas` | Open settings |
| `/bot bag Atlas` | Manage the bot's equipment and bag |
| `/bot on Atlas` · `/bot off Atlas` | Start or stop a bot |
| `/bot move Atlas` · `/bot tp Atlas` | Bring the bot to you or teleport to it |
| `/bot target Atlas` · `/bot invisible Atlas` | Toggle mob targeting or invisibility |
| `/bot skin Atlas <player>` | Apply a player's skin |
| `/bot delete Atlas` | Delete immediately. The menu offers a confirmation step. |
| `/bot stopall` | Stop all bots you can manage |
| `/bot reload` | Reload configuration as an admin |

## Build from source

With JDK 25, run `./gradlew clean build` on Linux or macOS, or `.\gradlew.bat clean build` in PowerShell. The JAR is written to `build/libs/`. The build checks that [English and Turkish translations](src/main/resources/lang) have matching keys and format arguments. Run `./gradlew checkTranslations` to check the translations separately.
