# Arch Golem

After a player kills enough villagers, each further kill has a chance to spawn a powerful hostile iron golem (**Arch-Golem**) near them.

Environment: Server-side / single-player.

## Mechanics

- Counts villager kills per player (Fabric persistent attachment + offline name cache).
- Kill credit: direct kill, tamed-pet owner or last player attacker.
- Overworld kills only.
- Once `kill_threshold` is reached, each new villager kill rolls `spawn_chance`.
- On success: sky-visible standable spot within `search_radius`: golem, thunder + particles, nausea; counter reset.
- If no valid spot: counter is **not** reset. Spawn will be retried at next kill.

## Commands (permission level 2 / gamemaster)

| Command                           | Description                     |
|-----------------------------------|---------------------------------|
| `/archgolem get <player>`         | Show kill count                 |
| `/archgolem reset <player>`       | Set kills to 0                  |
| `/archgolem set <player> <kills>` | Set kill count                  |
| `/archgolem config get`           | Shows the current configuration |

Suggestions use the server player list + local cache only (no Mojang calls).

## Config

File: `config/arch-golem.json`

Attribute values: absolute (`"200"`), multiplier (`"x2.5"` / `"*3"`) or offset (`"+2"`).

## License

[Apache-2.0](LICENSE)

## ToDo

- [ ] Optional loot drop on kill?
- [ ] Boss-bar?
- [ ] Force global-agro?
