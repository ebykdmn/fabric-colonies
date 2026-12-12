# Fabric Colonies

[![Modrinth](https://img.shields.io/badge/Modrinth-Download-1bd96a?style=for-the-badge&logo=modrinth&logoColor=white)](https://modrinth.com/mod/fabric-colonies)
[![CurseForge](https://img.shields.io/badge/CurseForge-Download-f16436?style=for-the-badge&logo=curseforge&logoColor=white)](https://www.curseforge.com/minecraft/mc-mods/fabric-colonies)
[![Minecraft](https://img.shields.io/badge/Minecraft-1.21.1%20Fabric-4caf50?style=for-the-badge)](https://fabricmc.net/)
[![License: MIT](https://img.shields.io/badge/License-MIT-blue?style=for-the-badge)](LICENSE)

**Fabric Colonies** is a standalone colony-building and settlement simulation mod for **Fabric 1.21.1**, **inspired by Raycoms & LDTTeam's MineColonies** and crafted from the ground up as a lightweight, native Fabric adaptation!

> **Inspiration & Credit:** This mod is an independent Fabric project **inspired by Raycoms & LDTTeam's MineColonies** and adapted natively for Fabric 1.21.1. It is not officially affiliated with LDTTeam or MineColonies.

---

## Key Features
- **8 Upgradeable Colony Huts (Levels 1–5):** Town Hall, Builder's Hut, Lumberjack's Hut, Miner's Hut, Farmer's Hut, Guard Tower, Citizen's House, and Warehouse — each with its own management GUI and storage.
- **Block-by-Block Construction:** Builders procedurally construct and upgrade every building step by step, supporting both **Normal Mode** (consumes materials from Builder's Hut / Warehouse) and **Free-Build Mode**.
- **Smart Colonist AI:**
  - **Farmer:** Clears grass/snow, flattens bumps, fills dips, replaces non-dirt ground with dirt, places **freeze-proof waterlogged top oak slab + torch irrigation**, maintains a front walkway, and harvests/replants striped Wheat, Carrot, and Potato rows.
  - **Lumberjack:** Chops nearby trees while protecting hut footprints and replants matching saplings.
  - **Miner:** Mines cobblestone/deepslate and level-scaled ores from Coal & Copper up to Diamonds, Emeralds, and rare Ancient Debris at Lv.5.
  - **Guard:** Patrols the settlement, protects citizens from hostile mobs, and rallies to your **Colony Rally Horn**.
  - **Courier:** Collects produced goods from worker huts and delivers them to the Warehouse.
- **Colony Tools, Commands & Config:** Starter **Supply Camp**, **Build Tool**, **Colony Rally Horn**, `/colony` commands, `config/fabriccolonies.json`, clean Java `ColonyIntegrationApi` for addons, and **English / Turkish** localization.

---

## Tested Environment
- **Minecraft:** `1.21.1`
- **Fabric Loader:** `0.20.1`
- **Fabric API:** `0.116.19+1.21.1`

---

## Building from Source
Ensure **JDK 21** is active (`JAVA_HOME`), then run:
```bash
./gradlew build
```

---

## Bug Reports & Feedback
Found a bug or have a feature idea? Open an issue on the [Issues page](https://github.com/Elimin-Ayari-Yok/fabric-colonies/issues)!

*Created by **[Elimin Ayarı Yok](https://github.com/Elimin-Ayari-Yok)***
