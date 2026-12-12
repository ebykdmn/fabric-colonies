# Fabric Colonies

**Fabric Colonies** is a standalone colony-building and settlement simulation mod for **Fabric 1.21.1**, **inspired by Raycoms & LDTTeam's MineColonies** and crafted from the ground up as a lightweight, native Fabric adaptation!

Found your own town, construct and upgrade 8 distinct medieval buildings block by block, recruit colonists with specialized jobs, defend your settlement with patrolling guards, and watch your village thrive — all without needing Forge/NeoForge!

> **Inspiration & Credit:** This mod is an independent Fabric project **inspired by Raycoms & LDTTeam's MineColonies** and adapted natively for Fabric 1.21.1. It is not officially affiliated with LDTTeam or MineColonies.

---

## Tested Environment
`fabric-colonies-1.0.0+1.21.1.jar` has been tested with:
- **Minecraft:** `1.21.1`
- **Fabric Loader:** `0.20.1`
- **Fabric API:** `0.116.19+1.21.1`

---

## Key Features

### 8 Upgradeable Colony Huts (Levels 1–5)
Every hut block opens a dedicated management GUI with storage slots, build/upgrade controls, progress tracking, and worker recall:
- **Town Hall Hut:** Founds your colony, expands colony radius per level, manages citizen recruitment, and tracks colony overview.
- **Builder's Hut:** Procedurally constructs and upgrades every building in your colony **block by block**, supporting both **Normal Mode** (pulls materials from Builder's Hut or Warehouse) and **Free-Build Mode** (toggleable in GUI or via command).
- **Lumberjack's Hut:** Finds and chops nearby trees cleanly (while respecting hut footprints), collects logs, sticks, and apples, and automatically replants matching saplings.
- **Miner's Hut:** Mines cobblestone, cobbled deepslate, and level-scaled ores — from coal and copper at Lv.1 up to iron, gold, redstone, lapis, diamonds, emeralds, and rare ancient debris at Lv.5.
- **Farmer's Hut:** Smart terraforming Farmer that clears foliage/snow, flattens bumps, fills dips, replaces non-dirt ground (sand/stone/gravel) with dirt, builds **freeze-proof waterlogged top oak slab + torch irrigation** (never freezes even in snowy/cold biomes!), keeps a paved doorway walkway, and plants/harvests neat striped rows of Wheat, Carrots, and Potatoes.
- **Guard Tower:** Trains armed Colony Guards who patrol your settlement, protect citizens and friendly villagers from hostile mobs, and respond to your Rally Horn.
- **Citizen's House:** Increases your colony's maximum citizen population cap as you build and upgrade houses.
- **Warehouse:** Employs a **Courier** who automatically collects produced resources from Lumberjack, Miner, and Farmer huts and centralizes them into the Warehouse for your Builder and colony.

### Essential Colony Tools & Progression
- **Colony Supply Camp:** Craft and right-click to unpack your starter Town Hall, Builder's Hut, tools, and starter materials.
- **Colony Build Tool:** Right-click a Hut block to inspect its footprint & upgrade material costs, or right-click air to view your colony status bar.
- **Colony Rally Horn:** Blow the horn to instantly rally all Colony Guards to your location during raids or night attacks.
- **Colonist Skill Leveling & Night Rest:** Colonists gain skill XP as they work (unlocking faster build and work speeds) and rest safely at night.

### Commands, Configuration & Localization
- **Commands (`/colony`):** `/colony info`, `/colony list`, `/colony rename <name>`, `/colony recruit`, `/colony freebuild <true|false>`, `/colony rally`, `/colony abandon`.
- **Configurable (`config/fabriccolonies.json`):** Customize colony radius, minimum colony spacing, citizen caps, build speed, worker action intervals, material requirements, auto-recruitment, and friendly-fire rules.
- **Addon Integration API:** Clean Java integration hooks (`ColonyIntegrationApi`) for third-party compatibility addons.
- **Languages:** English & Turkish (`en_us`, `tr_tr`).

---

## Türkçe Açıklama

**Fabric Colonies**, **Raycoms & LDTTeam'in MineColonies modundan esinlenerek** sıfırdan **Fabric 1.21.1** için uyarlanmış, tek başına çalışan yerel bir koloni kurma ve yerleşim simülasyonu modudur!

> **İlham & Teşekkür:** Bu mod, **Raycoms'un MineColonies** modundan esinlenilerek Fabric 1.21.1 ekosistemine uyarlanmış bağımsız bir projedir. LDTTeam / MineColonies ile resmi bir bağı yoktur.

### Test Edilen Sürümler
`fabric-colonies-1.0.0+1.21.1.jar` dosyası aşağıdaki sürümlerle birlikte test edilmiştir:
- **Minecraft:** `1.21.1`
- **Fabric Loader:** `0.20.1`
- **Fabric API:** `0.116.19+1.21.1`

### Özellikler
- **8 Yükseltilebilir Koloni Binası (Seviye 1–5):** Belediye Binası (Town Hall), İnşaatçı Kulübesi (Builder), Oduncu (Lumberjack), Madenci (Miner), Çiftçi (Farmer), Muhafız Kulesi (Guard Tower), Vatandaş Evi (Citizen's House) ve Depo (Warehouse).
- **Blok Blok İnşaat Sistemi:** İnşaatçınız binaları adım adım inşa eder ve yükseltir. İster malzeme toplayarak **Normal Modda**, ister arayüzden/komuttan açılabilen **Free-Build Modunda** oynayabilirsiniz.
- **Akıllı Meslek Yapay Zekası:**
  - **Çiftçi (Farmer):** Çalı/kar temizler, engebeli araziyi düzler, çukurları doldurur, kum/taş zemini toprağa çevirir, soğuk biyomlarda bile donmayan **suyla dolu üst meşe basamak + meşale** sulama sistemi kurar ve düzenli şeritler halinde buğday, havuç, patates ekip biçer.
  - **Oduncu (Lumberjack):** Yakındaki ağaçları keser, odun/çubuk/elma toplar ve fidanını geri diker.
  - **Madenci (Miner):** Seviyesine göre taş, kömür, bakır, demir, altın, kızıltaş, lapis, elmas, zümrüt ve 5. seviyede nadir Antik Kalıntı çıkarır.
  - **Muhafız (Guard):** Koloniyi düşman yaratıklara karşı devriye atarak korur ve **Koloni Borusu (Colony Rally Horn)** ile yanınıza toplanır.
  - **Kurye (Courier):** Üretim kulübelerindeki eşyaları toplayıp Depoya (Warehouse) taşır.
- **Başlangıç Ekipmanları:** Koloni Tedarik Kampı (Supply Camp), İnşaat Aracı (Build Tool) ve Muhafız Toplama Borusu (Colony Rally Horn).
- **Komutlar ve Ayarlar:** `/colony` komutları, `config/fabriccolonies.json` yapılandırma dosyası ve tam **Türkçe / İngilizce** dil desteği.

*Created by **Elimin Ayarı Yok***
