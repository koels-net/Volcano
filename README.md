# Volcano

> Volcano's changes were made with help from Claude, Anthropic's AI coding assistant.

[![License: MIT](https://img.shields.io/badge/license-MIT-blue.svg)](LICENSE)

Volcano is a fork of [Geyser](https://github.com/GeyserMC/Geyser) by GeyserMC, a bridge that lets Minecraft: Bedrock Edition players join Minecraft: Java Edition servers. It focuses on the problems Bedrock players notice most on Java servers:

- **Connection stability:** players whose connection stalls (mobile data, Wi-Fi roaming) or who hit a server lag spike are no longer blocked by the RakNet rate limiter and timed out. Outgoing packets are sent as soon as they're ready instead of on a 10ms tick.
- **NetherNet:** connections that freeze (the player stops receiving anything but stays connected) are closed after 30 seconds so the player can rejoin. Clients that sign their own identity token can join instead of getting a 401. Geyser now warns when a console on 26.70 or newer tries to join over plain HTTP, which those consoles no longer support.
- **LAN discovery (optional):** the server can appear under Friends > LAN Games for 26.60+ clients. Turn it on with `bedrock.signaling.lan-discovery.enabled` (off by default; only use it on trusted networks).
- **Server menus:** plugin menus (shops, kits, skyblock) no longer close when switching pages, and fake chests aren't placed under solid blocks where Bedrock won't open them.
- **Item translation:** enchantments and can-break/can-place-on lines hidden on Java stay hidden on Bedrock, and sprite/player-head text objects show their fallback text instead of raw ids.

Volcano is a drop-in replacement: it keeps Geyser's plugin ids, data folders, `/geyser` command, config format and API, so Floodgate, Geyser extensions and existing configs keep working. Please don't report Volcano bugs to GeyserMC; open an issue at https://github.com/koels-net/Volcano/issues instead.

Tuning (JVM system properties):

| Property | Default | What it does |
|---|---|---|
| `Geyser.RakAutoFlush` | `false` | `true` restores Geyser's behaviour of sending on RakNet's 10ms tick. |
| `Geyser.RakSessionTimeout` | `10000` | Milliseconds without traffic before a Bedrock player is disconnected. Raise for players on unreliable connections. |
| `Geyser.RakPacketLimit` | `120` | Datagrams per address per 10ms before excess is dropped (connected players) or the address is blocked for 10s (everyone else). |
| `Geyser.NetherNetStallSeconds` | `30` | Seconds a NetherNet connection may go without delivering data before it's closed. `0` turns this off. |

The rest of this README is Geyser's.

## What is Geyser?
Geyser is a proxy, bridging the gap between Minecraft: Bedrock Edition and Minecraft: Java Edition servers.
The ultimate goal of this project is to allow Minecraft: Bedrock Edition users to join Minecraft: Java Edition servers as seamlessly as possible. However, due to the nature of Geyser translating packets over the network of two different games, *do not expect everything to work perfectly!*

Special thanks to the DragonProxy project for being a trailblazer in protocol translation and for all the team members who have joined us here!

## Supported Versions

| Edition | Supported Versions                                                                                             |
|---------|----------------------------------------------------------------------------------------------------------------|
| Bedrock | 26.40, 26.41, 26.42, 26.43, 26.44, 26.45, 26.50, 26.51, 26.52, 26.60, 26.61, 26.62, 26.63, 26.64, 26.65, 26.66 |
| Java    | 26.3 (For older versions, [see this guide](https://geysermc.org/wiki/geyser/supported-versions/))              |

## Setting Up
Take a look [here](https://geysermc.org/wiki/geyser/setup/) for how to set up Geyser.

## Links:
- Website: https://geysermc.org
- Docs: https://geysermc.org/wiki/geyser/
- Download: https://geysermc.org/download
- Discord: https://discord.gg/geysermc
- Donate: https://opencollective.com/geysermc
- Test Server: `test.geysermc.org` port `25565` for Java and `19132` for Bedrock

## What's Left to be Added/Fixed
- Near-perfect movement (to the point where anticheat on large servers is unlikely to ban you)
- Some Entity Flags

## What can't be fixed
There are a few things Geyser is unable to support due to various differences between Minecraft Bedrock and Java. For a list of these limitations, see the [Current Limitations](https://geysermc.org/wiki/geyser/current-limitations/) page.

## Compiling
1. Clone the repo to your computer
2. Navigate to the Geyser root directory and run `git submodule update --init --recursive`. This command downloads all the needed submodules for Geyser and is a crucial step in this process.
3. Run `gradlew build` and locate to `bootstrap/build` folder.

## Contributing
Any contributions are appreciated. Please feel free to reach out to us on [Discord](https://discord.gg/geysermc) if
you're interested in helping out with Geyser.

## Libraries Used:
- [Adventure Text Library](https://github.com/KyoriPowered/adventure)
- [CloudburstMC Bedrock Protocol Library](https://github.com/CloudburstMC/Protocol)
- [GeyserMC's Java Protocol Library](https://github.com/GeyserMC/MCProtocolLib)
- [TerminalConsoleAppender](https://github.com/Minecrell/TerminalConsoleAppender)
- [Simple Logging Facade for Java (slf4j)](https://github.com/qos-ch/slf4j)
