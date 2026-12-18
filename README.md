# Fabric Colonies

[![Modrinth](https://img.shields.io/badge/Modrinth-Download-1bd96a?style=for-the-badge&logo=modrinth&logoColor=white)](https://modrinth.com/mod/fabric-colonies)
[![CurseForge](https://img.shields.io/badge/CurseForge-Download-f16436?style=for-the-badge&logo=curseforge&logoColor=white)](https://www.curseforge.com/minecraft/mc-mods/fabric-colonies)
[![Minecraft](https://img.shields.io/badge/Minecraft-1.20.1%20%7C%201.21.1%20%7C%2026.4-4caf50?style=for-the-badge)](https://fabricmc.net/)
[![License: MIT](https://img.shields.io/badge/License-MIT-blue?style=for-the-badge)](LICENSE)

**Fabric Colonies** is a standalone colony-building and settlement simulation mod for **Fabric** (`1.20.1`, `1.21.1`, and `26.4`), **inspired by Raycoms & LDTTeam's MineColonies** and built from the ground up as a single lightweight, zero-mixin native Fabric mod!

> **Inspiration & Credit:** This mod is an independent Fabric project **inspired by Raycoms & LDTTeam's MineColonies** and adapted natively for Fabric. It is not officially affiliated with LDTTeam or MineColonies.

---

## Key Features (v2.0.0)
- **12 Upgradeable Colony Huts (Levels 1–5):** Town Hall, Builder's Hut, Citizen's House, Warehouse, Lumberjack's Hut, Miner's Hut, Farmer's Hut, Guard Tower, Fisherman's Hut, Cook's Hut, Herder's Hut, and Blacksmith's Hut — each with 5 vanilla architectural themes (**Oak, Spruce, Birch, Stone, Desert**) and 4-way rotation.
- **5-Mode Miner + Live 3D Wireframe Preview:** Hold the **Mine Marker** and `Sneak + Right-Click` to cycle modes with a live 3D white wireframe preview:
  1. **3×3 Tunnel / Shaft** (horizontal into walls, vertical into ground)
  2. **8×8×3 Underground Room**
  3. **11×11 Terrain Flatten**
  4. **3×4 Straight Descending Stairs** (seals intrusive flowing water/lava)
  5. **9×9 Open-Top Quarry**
- **Town Hall Citizen Control Center (`Folk`):** View every colonist's live HP, Hunger Bar, Backpack usage, position, and status — switch professions on the fly, Recall citizens, and use the **1-click Guard Target Picker** to assign Guards to Patrol or escort specific workers.
- **Demand-Driven Blacksmith & Postbox Logistics:**
  - **Blacksmith** automatically crafts tools (`Fishing Rod`, `Axe`, `Pickaxe`, `Hoe`, `Shears`) and `4× Torch` whenever colony workers request them.
  - **54-Slot Hopper-Compatible Postbox:** Place anywhere, pipe chests via Hoppers, and **Couriers** automatically route supplies to requesting huts and collect produced goods.
- **Smart Colonist AI & Life:**
  - **Builder:** Block-by-block construction with smart in-backpack crafting (logs → planks → stairs/slabs/doors, coal+stick → torches) and overlapping-footprint protection.
  - **Lumberjack:** Uses Scaffolding to chop tall trees cleanly, replants saplings, and actively gathers dropped saplings, apples, sticks, and logs.
  - **Farmer:** Levels uneven terrain, replaces sand/terracotta with dirt, builds freeze-proof waterlogged irrigation, and harvests/replants striped crops.
  - **Herder:** Prepares grass pasture & perimeter fence, breeds livestock, and respects configurable per-species adult keep limits (Cows, Sheep, Pigs, Chickens — never culls babies).
  - **Cook & Citizen Hunger:** Citizens carry a real 36-slot backpack, have a gentle Hunger Bar, and request meals when hungry while the Cook turns raw ingredients into food for the whole colony.
  - **Guard:** Protects citizens (ignores Creepers & Endermen to avoid colony destruction), collects mob loot into the Guard Tower, and responds to the **Colony Rally Horn**.
  - **132 Unique Names:** Every colonist in a colony gets a unique Basic-Latin name.
- **Interactive 2-Page Colony Guide Book (`Koloni Rehberi`):** Built-in handbook and REI-style 3×3 visual crafting recipe viewer (no REI/JEI required), with full **English & Turkish** localization.

---

## Branches & Supported Minecraft Versions
| Branch | Minecraft | Loader | Fabric API | Java |
| :--- | :--- | :--- | :--- | :--- |
| `main` (default) | `1.21.1` | Fabric `0.16.5+` | `0.116.x+1.21.1` | Java 21 |
| `1.20.1` | `1.20.1` | Fabric `0.15.0+` | `0.92.x+1.20.1` | Java 17 |
| `26.4` | `26.4` | Fabric `0.20.1+` | `0.169.4+26.4` | Java 25 |

Pre-built JARs for all 3 versions are available on the **[Releases page](https://github.com/ebykdmn/fabric-colonies/releases)**, **[Modrinth](https://modrinth.com/mod/fabric-colonies)**, and **[CurseForge](https://www.curseforge.com/minecraft/mc-mods/fabric-colonies)**.

---

## Building from Source
Check out the branch for your target Minecraft version (`main` for `1.21.1`, `1.20.1`, or `26.4`), set the matching JDK (`JAVA_HOME`), and run:
```bash
./gradlew test build
```

---

## Bug Reports & Feedback
Found a bug or have a feature idea? Open an issue on the [Issues page](https://github.com/ebykdmn/fabric-colonies/issues)!

*Created by **Elimin Ayarı Yok** ([GitHub](https://github.com/ebykdmn) · [YouTube](https://www.youtube.com/@eliminayariyok))*
