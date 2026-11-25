<div align="center">

# 💸 ExpenseFlow — Java Android Clone

**A fully offline personal-finance tracker, written in pure Java + XML.**
No accounts. No servers. No network permission.

![Platform](https://img.shields.io/badge/Platform-Android-3DDC84?logo=android&logoColor=white)
![Language](https://img.shields.io/badge/Language-Java%2017-ED8B00?logo=openjdk&logoColor=white)
![UI](https://img.shields.io/badge/UI-XML%20%2B%20Material%203-0F7A4A)
![Storage](https://img.shields.io/badge/Storage-SQLite-003B57?logo=sqlite&logoColor=white)
![minSdk](https://img.shields.io/badge/minSdk-24-F2C73D)
![Network](https://img.shields.io/badge/Network-none-success)

<br>

<img src="docs/screenshots/onboarding.png" width="22%" alt="Onboarding"/>
<img src="docs/screenshots/home.png" width="22%" alt="Home"/>
<img src="docs/screenshots/add.png" width="22%" alt="Add transaction"/>
<img src="docs/screenshots/analytics.png" width="22%" alt="Analytics"/>

</div>

---

## 📑 Contents

- [Features](#-features)
- [Architecture](#-architecture)
- [Navigation map](#-navigation-map)
- [Data model](#-data-model)
- [Key flows](#-key-flows)
- [Project structure](#-project-structure)
- [Tech stack](#-tech-stack)
- [Build & run](#-build--run)
- [Design system](#-design-system)
- [Design decisions & limits](#-design-decisions--limits)

---

## ✨ Features

| Area | What you get |
|---|---|
| 🏠 **Home** | Time-aware greeting, animated **today's spending** hero with delta vs. yesterday, week / month totals, category donut, Mon–Sun bar chart (peak bar in gold), recent transactions |
| 🧾 **History** | Live search, **filter sheet** (type, date range, multi-select categories, min/max amount) with active-filter chips and badge, 4 sort orders, totals for the *filtered* set, day-grouped list, separate *empty* vs *no-match* states |
| ➕ **Add / Edit** | Expense/Income toggle (accent follows type), per-transaction currency, category chips, long-press to delete custom categories, date & time pickers, event assignment, **voice-dictated notes**, **receipt photo** (camera or gallery) |
| 🗑 **Undo delete** | Tap any transaction → View Receipt / Modify / Delete. Deletion shows an **Undo** snackbar; the receipt file is removed only after the undo window closes |
| 📈 **Analytics** | Compare **any two days / weeks / months**, per-category "movers", and a dashboard of four charts: Income vs Expense, category donut, 12-month trend, cumulative line |
| 🗂 **Events** | Named workspaces (a trip, a wedding) with their own **Transactions · Analytics · Add** tabs; their transactions still appear in the main history |
| 📄 **Reports** | Generate **PDF** or **Excel (.xlsx)** for any date range; library with search, sort, open, share, rename, delete |
| 🔐 **Backup** | Export everything — transactions, events, categories **and receipt images** — to one JSON file; restore replaces all data after a confirmation |
| 👋 **Onboarding** | Three-step first-run welcome |

---

## 🏗 Architecture

A deliberately small, layered, single-module app: **UI → Data**. Fragments read and write through a singleton SQLite helper; there is no framework between them.

```mermaid
flowchart TB
    subgraph UI["ui — Activities & Fragments"]
        direction TB
        OB[OnboardingActivity]
        MA[MainActivity<br/>bottom nav + drawer]
        HA[HostActivity<br/>pushed screens]
        HF[HomeFragment]
        HI[HistoryFragment]
        AF[AddFragment]
        RF[ReportsFragment]
        BF[BackupFragment]
        AN[AnalyticsFragment]
        EF[EventsFragment]
        UIX[Ui · TxAdapter · Prefs]
    end

    subgraph VIEW["view — custom Canvas charts"]
        BC[BarChartView]
        DV[DonutView]
        LC[LineChartView]
    end

    subgraph DATA["data — persistence & logic"]
        DB[(Db<br/>SQLiteOpenHelper)]
        EX[Exporter<br/>PDF + XLSX]
        FM[Fmt · Cats]
        M[Tx · Ev models]
    end

    subgraph STORE["On-device storage"]
        SQL[(expenseflow_clone.db)]
        FS[/filesDir/receipts<br/>filesDir/reports/]
        SP[(SharedPreferences)]
    end

    OB --> MA
    MA --> HF & HI & AF & RF & BF
    MA -- drawer --> HA
    HA --> AN & EF & AF & HI
    HF & AN --> VIEW
    UI --> DB
    RF --> EX
    DB --> SQL
    EX --> FS
    BF --> FS
    UIX --> SP
    DB --- M
    UI --- FM
```

> **Why no ViewModel / Room / DI?** The brief was clean, modular, Java-only code. SQLite + Fragments keeps the dependency list to four AndroidX/Material artifacts and the control flow easy to follow.

---

## 🧭 Navigation map

```mermaid
flowchart LR
    S([Launch]) --> O[Onboarding<br/>first run only]
    O --> M

    subgraph M["MainActivity — 5 tabs"]
        direction LR
        H[🏠 Home] --- Hi[🧾 History] --- A[➕ Add] --- R[📄 Reports] --- B[🔐 Backup]
    end

    M -. ☰ drawer .-> D{{Drawer}}
    D --> AN[✨ Advanced Analytics]
    D --> EV[🗂 Events]
    D --> R
    D -- Export Data --> R
    D --> AB[ℹ️ About]

    H -- See All --> Hi
    H -- CTA --> AN
    Hi & H -- tap row --> SH[[Actions sheet]]
    SH --> ED[Edit Transaction]
    SH --> RV[Receipt viewer]
    SH --> UN[Delete + Undo snackbar]

    EV --> EW

    subgraph EW["Event workspace — own bottom nav"]
        direction LR
        T[Transactions] --- EA[Analytics] --- EAd[Add]
    end

    A -- save --> H
```

---

## 🗄 Data model

```mermaid
erDiagram
    EV ||--o{ TX : "groups (event_id, 0 = none)"
    EV {
        int  id PK
        text name
        int  created
    }
    TX {
        int  id PK
        real amount
        text category
        int  expense "1 = expense, 0 = income"
        int  date "epoch millis"
        text note
        text receipt "file name in filesDir/receipts"
        int  event_id FK
        text currency "ISO 4217, per row"
    }
    CAT {
        int  id PK
        text name UK "user-created expense categories"
    }
```

- Currency is stored **per transaction**, so changing the default never relabels history.
- Deleting an event **un-scopes** its transactions (`event_id = 0`) rather than deleting them.
- Built-in categories live in code (`Cats`); only user categories are in the `cat` table (seeded with *Food, Travel, Shopping*).

---

## 🔄 Key flows

### Saving a transaction

```mermaid
sequenceDiagram
    actor U as User
    participant A as AddFragment
    participant D as Db (SQLite)
    participant M as MainActivity
    participant H as HomeFragment

    U->>A: amount + category + (note / receipt)
    U->>A: tap Save
    A->>A: validate (amount > 0, category set)<br/>guard against double-tap
    A->>D: save(Tx)
    D-->>A: row id
    A->>A: reset form
    A->>M: goHome()
    M->>H: show() → refresh()
    H->>D: transactions(0)
    H-->>U: hero, charts & list updated
```

### Delete with Undo

```mermaid
sequenceDiagram
    actor U as User
    participant S as Actions sheet
    participant D as Db
    participant SB as Snackbar (4 s)
    participant FS as Receipt file

    U->>S: Delete
    S->>D: delete(id)
    S->>SB: show "Transaction deleted · UNDO"
    alt UNDO tapped
        U->>SB: UNDO
        SB->>D: restore(tx) — same id
    else window closes
        SB->>FS: delete receipt file
    end
```

### Report export

```mermaid
flowchart LR
    G[Generate Report] --> P[Date-range picker]
    P --> F{Format sheet}
    F -- PDF --> T1[Background thread]
    F -- Excel --> T1
    T1 --> E1[Exporter.pdf<br/>android.graphics.pdf]
    T1 --> E2[Exporter.xlsx<br/>zip + SpreadsheetML]
    E1 & E2 --> W[(filesDir/reports)]
    W --> L[Reports list]
    L --> O[Open] & Sh[Share via FileProvider] & Rn[Rename] & De[Delete]
```

### Backup & restore

```mermaid
flowchart TB
    subgraph Backup
        B1[Export backup file] --> B2[SAF: CreateDocument]
        B2 --> B3[JSON: tx + events + categories<br/>receipts as Base64]
    end
    subgraph Restore
        R1[Restore from file] --> R2[SAF: OpenDocument]
        R2 --> R3{{Confirm: replaces all data}}
        R3 --> R4[Parse & validate JSON]
        R4 --> R5[Write receipts<br/>file name sanitised — no path traversal]
        R5 --> R6[Db.replaceAll — single DB transaction]
    end
```

---

## 📂 Project structure

```text
Java_Clone/
├── app/src/main/
│   ├── AndroidManifest.xml
│   ├── java/com/expenseflow/clone/
│   │   ├── data/
│   │   │   ├── Db.java            SQLite helper: tx, events, categories, atomic replace
│   │   │   ├── Tx.java / Ev.java  models
│   │   │   ├── Fmt.java           money (₹ lakh grouping) + date helpers
│   │   │   ├── Cats.java          category colours & icons
│   │   │   └── Exporter.java      PDF (PdfDocument) + XLSX (zip) writers
│   │   ├── ui/
│   │   │   ├── OnboardingActivity · MainActivity · HostActivity
│   │   │   ├── HomeFragment · HistoryFragment · AddFragment
│   │   │   ├── AnalyticsFragment · EventsFragment
│   │   │   ├── ReportsFragment · BackupFragment
│   │   │   └── TxAdapter · Ui · Prefs · Refreshable
│   │   └── view/
│   │       └── BarChartView · DonutView · LineChartView   (Canvas)
│   └── res/ layout · drawable · menu · values · xml
├── docs/screenshots/
├── ExpenseFlowClone-debug.apk
└── build.gradle · settings.gradle · gradle/
```

---

## 🧰 Tech stack

| Layer | Choice |
|---|---|
| Language | **Java 17** — no Kotlin, Flutter or Compose |
| UI | XML layouts, Material 3 components, RecyclerView, DrawerLayout |
| Charts | Hand-written `Canvas` views (no chart library) |
| Persistence | `SQLiteOpenHelper`, `SharedPreferences`, app-private files |
| Reports | `android.graphics.pdf.PdfDocument`; minimal SpreadsheetML written via `java.util.zip` |
| Sharing / files | `FileProvider`, Storage Access Framework |
| Voice / camera | `RecognizerIntent`, `ActivityResultContracts.TakePicture` |
| Build | Gradle 8.10.2 · AGP 8.7.3 · compileSdk 35 · minSdk 24 |

Dependencies: `appcompat`, `material`, `recyclerview`, `drawerlayout` — nothing else.

---

## 🚀 Build & run

**Prerequisites:** Android SDK (platform 35), JDK 17 or 21.

```bash
git clone https://github.com/Karman580/EWA_PROJECT-EXPENSEFLOW.git
cd EWA_PROJECT-EXPENSEFLOW

# 1. point Gradle at your JDK and SDK
#    - edit org.gradle.java.home in gradle.properties (or delete that line)
echo "sdk.dir=$HOME/Library/Android/sdk" > local.properties

# 2. build
./gradlew assembleDebug

# 3. install on a running emulator / device
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Or just install the prebuilt **`ExpenseFlowClone-debug.apk`** from the repo root.

---

## 🎨 Design system

Ported from the original app's *deep green + rationed gold* language.

| Token | Hex | Use |
|---|---|---|
| ![](https://img.shields.io/badge/-0F7A4A-0F7A4A) Primary | `#0F7A4A` | Brand, income, selected states |
| ![](https://img.shields.io/badge/-0B3D2A-0B3D2A) Deep green | `#0B3D2A` | Headings, drawer, dark surfaces |
| ![](https://img.shields.io/badge/-F2C73D-F2C73D) Gold | `#F2C73D` | The single accent: primary CTA, peak bar, delta text |
| ![](https://img.shields.io/badge/-A33F22-A33F22) Rust | `#A33F22` | Expenses (sits with gold, unlike fire-engine red) |
| ![](https://img.shields.io/badge/-F4FAF6-F4FAF6) Ground | `#F4FAF6` | App background (faint green) |

Gold is an accent, never a large fill; gold text on light surfaces uses the darker `#7A5F16`.

---

## 🧠 Design decisions & limits

- **Offline by construction** — the manifest declares no `INTERNET` permission.
- **Receipts are copied into app storage**, so they survive the source photo being deleted, and are bundled into backups.
- **Restore is hardened:** receipt names are reduced to a bare file name (no `../`), and the whole replace runs in a single DB transaction.
- **Voice dictation uses the system recogniser** (`RecognizerIntent`), so no microphone permission is needed; the live partial-results animation from the original is not reproduced.
- **Current limits:** light theme only; no mascot; no automated test suite; Indian digit grouping only for INR (other currencies use Western grouping).

---

<div align="center">

Made with ☕ and Java · **Track. Compare. Save.**

</div>
