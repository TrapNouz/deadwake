# Deadwake

A Project Zomboid-style zombie survival mod for **Fabric, Minecraft 26.3**.

Zombies are slow but everywhere, the world gets harder every day, only a real horde can break down your door, and a single bite can kill you three days later. The full design and roadmap are in [DESIGN.md](DESIGN.md).

> **Made with [Claude](https://claude.ai) and tested by [TrapNouz](https://github.com/TrapNouz).**

[![Build and test](https://github.com/TrapNouz/deadwake/actions/workflows/build.yml/badge.svg)](https://github.com/TrapNouz/deadwake/actions/workflows/build.yml)
[![Latest release](https://img.shields.io/github/v/release/TrapNouz/deadwake)](https://github.com/TrapNouz/deadwake/releases/latest)

## Download

Get the jar from the [latest release](https://github.com/TrapNouz/deadwake/releases/latest) and put it in your `mods` folder with **Fabric Loader 0.20.1+** and **Fabric API** for **Minecraft 26.3**. It needs **Java 25**. Install it on the server and on every client (the client part draws the wounds, health bars and HUD). [Mod Menu](https://modrinth.com/mod/modmenu) is optional and adds an in-game settings screen.

What changed in each version is in [CHANGELOG.md](CHANGELOG.md).

## Features

### Zombies
- **Slow vanilla zombies.** Day 1 zombies have 0.21 speed, about 1.9 blocks a second (vanilla zombies are 0.23, about 2.3). You walk at 4.3, so you can get away, but they keep coming. By day 30 they reach 0.27, about 3.2 blocks a second.
- **No burning in daylight.** Day is still dangerous; it's just the best time to scavenge. You can turn burning back on in the config.
- **No baby zombies.** Any zombie that would be a baby (spawned, summoned or loaded from an old save) is an adult.

### Health bars
- Mobs within 24 blocks have a rusty, blood-filled health bar. Damage you just dealt shows as a pale chunk that drains away.
- Skulls beside the bar show how dangerous the mob is (1–5). For zombies this is the current day tier, and a zombie with the cave boost has skulls with **glowing red eyes**.
- Passive animals only get a bar once they're hurt. All of this can be changed in the config.

![Health bars](docs/screenshots/health_bars.png)

### Caves are worse
- Zombies spawn in dark caves around you when you are underground (8+ blocks below the surface, no sky above), 16–40 blocks away and within 16 blocks up or down.
- **Underground, zombies are 2x faster, hit 2x harder and have 1.5x health.** The boost goes away if they follow you back to the surface.

### Zombies show their wounds
- Every hit sprays blood where it landed. A hit to the head makes the zombie stagger.
- **A killing blow to the head takes the head off.** The helmet falls off, and sometimes the head drops (25%).
- **Hard hits to an arm (5+ damage, like a sword or axe) can cut it off.** The arm drops whatever it was holding, and the zombie hits 35% weaker for each lost arm.
- Zombies flinch when hit and get bloodier as they lose health (three blood levels).
- **Dead zombies topple like a real body.** They fall away from the killing blow, pivoting on their feet and speeding up as they go. They hit the ground with a bounce, arms flung up then splayed out, and lie there for 4 seconds.
- **Severed heads and arms fly off with physics.** They tumble through the air leaving a blood trail, bounce off the ground and walls, settle flat, and sink away after 20 seconds.

![Falling](docs/screenshots/death_falling.png)
![Hitting the ground while the head bounces away](docs/screenshots/death_landed.png)
![The body and the head at rest](docs/screenshots/death_corpse.png)

![A zombie losing its head](docs/screenshots/zombie_decapitated.png)
![Both arms cut off, badly hurt](docs/screenshots/zombie_armless.png)

### Difficulty that rises by day
| Tier | Days | Speed | Health | Damage | Max near you | Group size | Bite chance | Night horde |
|---|---|---|---|---|---|---|---|---|
| 1 | 1–3 | 0.21 | 20 | 4 | 10 | 1–3 | 6% | none |
| 2 | 4–7 | 0.22 | 22 | 4 | 13 | 1–3 | 8% | 15%, 10–14 zombies |
| 3 | 8–14 | 0.23 | 26 | 5 | 16 | 2–4 | 12% | 25%, 12–18 zombies |
| 4 | 15–29 | 0.25 | 30 | 6 | 20 | 2–5 | 15% | 35%, 14–22 zombies |
| 5 | 30+ | 0.27 | 34 | 7 | 26 | 3–6 | 20% | 50%, 16–25 zombies |

Speed is the zombie's speed stat: 0.21 is about 1.9 blocks a second and 0.27 about 3.2. You walk at 4.3 and sprint at 5.6.

Zombies that are already loaded update when the tier changes. A message announces each new day.

### Fair spawning
- No zombies spawn within 48 blocks of world spawn on day 1, 32 on day 2 and 16 on day 3.
- Zombies spawn 24–56 blocks away, preferably behind you, in small spread-out groups.
- They only spawn on natural ground (grass, dirt, sand, stone, snow and so on), never on your roof or floors. Out of the sky's view they need darkness, so lit tunnels and rooms stay clear.
- Each player has a cap on nearby zombies, lower during the day (60% of the night cap).
- Husks spawn in deserts. Vanilla zombie spawning is replaced by this spawner.

### Doors only fall to a horde
- **Fewer than 10 zombies can't break a wooden door.** It shakes and splinters, but holds, and heals over time.
- **10 or more zombies:** a crack overlay grows across both halves of the door. Then it bursts apart with a crash, a shower of splinters and dropped sticks.
- **Iron doors need 20 zombies** and take longer.
- Zombies that reach a door stay on it, and nearby zombies join in, but only if what they're hunting is on the other side.
- The banging carries: zombies up to 24 blocks away come to see what the noise is.

![Door cracking under a horde](docs/screenshots/door_cracking.png)
![The horde breaks through](docs/screenshots/door_broken.png)

### Noise
Idle zombies walk over to investigate noises. Sneaking halves the noise you make.

| Noise | Heard from |
|---|---|
| Sprinting | 12 blocks |
| Opening or closing a door, trapdoor or gate | 10 blocks |
| Breaking a block | 14 blocks |
| Fighting | 16 blocks |
| Zombies pounding on a door | 24 blocks |

### Wounds and infection
Each zombie hit can leave a wound. Armour lowers the odds.
- **Scratch:** 7% chance of infection.
- **Laceration:** you bleed for 45 seconds (about 4½ hearts if untreated); 25% chance of infection.
- **Bite:** you bleed for 30 seconds, and you are **always infected**.

While you bleed, and once the infection reaches sickness, you don't regenerate health naturally.

Every wound shows as an effect with a timer, and a panel on the left of the screen lists what you have, its countdown and what to do:
- **Scratched / Lacerated / Bitten:** the wound stays open for half a day (10 minutes). While it's open, disinfectant can still clean it.
- **Bleeding:** counts down until it stops on its own.
- **Infected:** counts down until the next stage, or until death when terminal.

Hover over an effect in your inventory for a full explanation. Medical items explain what they treat when you hover over them.

![Wound panel](docs/screenshots/hud_conditions.png)
![Effect explanation](docs/screenshots/hud_effect_tooltip.png)
![Medical item tooltip](docs/screenshots/hud_item_tooltip.png)

The infection runs on in-game time (one Minecraft day is 20 real minutes):

| Stage | Starts after | Symptoms |
|---|---|---|
| Incubating | right away | None, and no icon. You won't know unless you were bitten. |
| Fever | ½ day | Infected icon, hunger, nausea spells |
| Sickness | 1½ days | Weakness, slowness |
| Terminal | 2½ days | Heavy debuffs, darkness, health draining |
| Death | 3 days | You die and **rise as a zombie** wearing your armour and holding your weapon, with your name over its head |

Milk doesn't cure it.

![Infected icon](docs/screenshots/infected_icon.png)
![Infected player risen as a zombie](docs/screenshots/risen_zombie.png)

### Treatment
| Item | Recipe | Effect |
|---|---|---|
| Bandage | 2 paper + string (makes 2), or white wool (makes 3) | Stops bleeding, heals 1 heart |
| Disinfectant | glass bottle + red mushroom + sugar | Cures an infection **only before the fever starts** |
| Antibiotics | fermented spider eye + glistering melon + brown mushroom + paper | Cures incubation and fever. Pushes sickness back to fever. Useless when terminal. |
| Zombie Cure Serum | golden apple + fermented spider eye + ghast tear + zombie blood + glass bottle | Cures any stage, then leaves you weak for 2 minutes |
| Zombie Blood Sample | dropped by zombies you kill (8%) | Serum ingredient |

![Items](docs/screenshots/items.png)

The medical items are 3D, and you use them with both hands, step by step: you twist the cap off the pill bottle, flick it away and shake the pills into your palm; uncap the disinfectant and pour it over your forearm; wind the bandage round your arm three times and pull it tight; pull the needle cap off the syringe, flick it, inject and press the plunger.

![Using antibiotics, disinfectant, a bandage and the serum with both hands](docs/screenshots/medical_animations.png)

Each one has its own sounds, timed to the animation: the bandage tears, swishes round your arm and is pulled tight; the disinfectant cap clicks open and the liquid glugs and fizzes on the wound; the pills rattle before you swallow; the syringe is flicked, pricks, and its plunger squeaks down. [Watch and listen (17 s video)](docs/media/medical_items.mp4).

Medical supplies also turn up in village houses, temples, dungeons, mineshafts, shipwrecks, igloos, outposts, pyramids, jungle temples, strongholds and ancient cities.

## Compatibility

- **Mod Menu** (optional): adds the settings screen.
- **Punchy!** (first-person animations): works together. The 3D medical items show in Punchy!'s hands, and Deadwake's use animations play while you use them.

## Settings

Every number lives in `config/deadwake.json`. With [Mod Menu](https://modrinth.com/mod/modmenu) installed (optional), open **Mods → Deadwake →** the settings button to change the main ones in game. Hover over a setting to see what it does. Changes are saved when you close the screen and apply right away in a world you host. On a server, the server's own config file is what counts. After editing the file by hand, use `/deadwake reload`. Changes to vanilla spawn replacement and medical loot need a restart.

The settings screen is frosted glass in the style of OneConfig: categories and search on the left, a card for every setting with a short description, sliding switches, draggable sliders and a reset arrow on anything you've changed. It works from any mod list that uses Mod Menu's API, including OneConfig's, even where that list keeps click events to itself.

![Deadwake settings](docs/screenshots/modmenu_settings.png)
![Sliders and reset](docs/screenshots/modmenu_slider.png)
![Search](docs/screenshots/modmenu_search.png)
![Deadwake in Mod Menu](docs/screenshots/modmenu_list.png)

## Commands

| Command | Who | What it does |
|---|---|---|
| `/deadwake` | everyone | Shows the day, tier and current settings |
| `/deadwake status` | everyone | Shows your bleeding and infection state |
| `/deadwake horde [size]` | op | Spawns a horde near you that hunts you |
| `/deadwake testdoor [zombies] [iron]` | op | Builds a hut with a villager behind a door and spawns zombies outside |
| `/deadwake infect <incubating\|fever\|sickness\|terminal\|dying>` | op | Infects you at that stage (for testing) |
| `/deadwake bleed` | op | Makes you bleed (for testing) |
| `/deadwake cure` | op | Cures infection and bleeding |
| `/deadwake reload` | op | Reloads `config/deadwake.json` |

## Building and testing

Requires **Java 25**.

```
./gradlew build              # jar in build/libs/
./gradlew runClient          # play in a dev client
./gradlew runClientGameTest  # automated end-to-end tests in a real client
```

The automated tests create a world and check:
- day tiers
- daylight
- the spawner rules
- noise
- horde door breaking, with screenshots
- wounds and bleeding
- each medical item, used with a real right-click
- milk not curing the infection
- zombie blood drops, recipes and loot
- dying while infected, including that no items are duplicated
- cave spawning and the cave boost
- decapitation and cutting off arms, with screenshots
- the death fall and flying body parts, with screenshots
- wound timers, tooltips, health bars and no baby zombies, with screenshots
- the Mod Menu entry and settings screen, with screenshots

To run the tests on a machine with no display, use Xvfb and set `DEADWAKE_HEADLESS_TEST=1` and `LIBGL_ALWAYS_SOFTWARE=1`.

## Releases

Releases are automatic. Every push to `main` is built and tested in a real game client by GitHub Actions; if everything passes, the jar is attached to the release for the version in `gradle.properties`.
- To ship fixes for the current version, just push to `main`: the release's jar is replaced.
- To start a new version, raise `version` in `gradle.properties` and add a section for it at the top of `CHANGELOG.md`. The next push to `main` creates that release, with the changelog section as its notes.

**Version numbers** go up by one each release, from `.1` to `.10`, then the first number goes up: 3.1, 3.2, 3.3 … 3.9, 3.10, then 4.0, 4.1 … 4.10, then 5.0, and so on. The release step refuses any other format. (Releases before 3.1 used the older 0.x.y numbers.)

## Contributing

Issues and pull requests are welcome. Please run `./gradlew build runClientGameTest` before opening a pull request; the same checks run on every pull request.

## Credits

- **Code, art and tests:** made with [Claude](https://claude.ai), Anthropic's AI, through Claude Code.
- **Idea, direction and playtesting:** [TrapNouz](https://github.com/TrapNouz), who plays every version in game and reports what to fix.

## License

Deadwake is open source under the [MIT License](LICENSE).

