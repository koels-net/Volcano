Volcano is a fork of [Geyser](https://github.com/GeyserMC/Geyser) 2.12.2 (Java 26.3, Bedrock 26.40–26.70). It's a drop-in replacement: same plugin ids, data folders, `/geyser` command, config and API, so Floodgate and Geyser extensions keep working.

Download the jar for your platform below.

**Connection stability**
- Players whose connection stalls or who hit a lag spike are no longer blocked by the RakNet rate limiter and timed out.
- Packets are sent as soon as they're ready instead of on a 10ms tick.
- NetherNet connections that freeze are closed after 30 seconds so the player can rejoin.
- Clients that sign their own identity token can join over NetherNet instead of getting a 401.
- A warning is logged when a console on 26.70+ tries to join over plain HTTP, which those consoles no longer support.

**Server menus**
- Plugin menus no longer close when switching pages.
- Fake chests aren't placed under solid blocks where Bedrock won't open them.

**Item translation**
- Enchantments and can-break/can-place-on lines hidden on Java stay hidden on Bedrock.
- Sprite and player-head text objects show their fallback text instead of raw ids.

**New: LAN discovery (optional)**
- The server can appear under Friends > LAN Games for 26.60+ clients. Turn it on with `bedrock.signaling.lan-discovery.enabled` (off by default).

See the [README](https://github.com/koels-net/Volcano#readme) for tuning options. Report bugs at https://github.com/koels-net/Volcano/issues, not to GeyserMC.
