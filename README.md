<div align="center">

# SlopArmax

**Mine and manage Armaxcoin testnet coins on your phone or computer.**

[**Download**](https://github.com/korrb/armax-coin/releases/latest) · [Features](#features) · [How it works](#how-it-works) · [Safety](#safety-and-warnings) · [Privacy](#recovery-phrase-and-network-connections)

Android · Windows · Linux · macOS

</div>

> [!WARNING]
> **Testnet only.** tARMX has no monetary value. No mainnet launch, listing or conversion is promised.

> [!IMPORTANT]
> SlopArmax is a **community fork** of [armaxcoincore/armax-coin](https://github.com/armaxcoincore/armax-coin), not an official upstream release. Its apps, builds, signing keys and checksums are the responsibility of this fork's maintainer.

## What's new in 0.9.0

- **Calmer design (Android and desktop):** the balance card is a plain surface with the accent on the balance, only Mining stands out among the shortcuts, emoji-style symbols are now line icons, and a dot next to the name shows when mining is on.
- **Pool rewards on Home (Android):** shown as a card stack, tap to open.
- **No gray touch highlight (Android).**
- **Upstream updates** (up to 2 Jan 2027): mining core, stratum and target validation hardening.

## What's new in 0.8.1

- **Landscape (Android):** the menu moves to the side and Mining uses two columns.
- **Scrolling (Android):** fixed the page staying shifted over the header after pulling past the end.
- **Logo:** the welcome screen (Android and desktop), lock screen and desktop sidebar now use the app coin.
- **Upstream security updates** (up to 30 Dec 2026): wallet, send, core and node hardening, with the Android send command updated to match.

## Screenshots

<table>
  <tr>
    <td align="center"><img src="docs/screenshots/home.jpg" width="240" alt="SlopArmax Home screen"><br><sub>Home</sub></td>
    <td align="center"><img src="docs/screenshots/history.jpg" width="240" alt="SlopArmax History screen"><br><sub>History</sub></td>
    <td align="center"><img src="docs/screenshots/mining.jpg" width="240" alt="SlopArmax Mining screen"><br><sub>Mining</sub></td>
    <td align="center"><img src="docs/screenshots/network.jpg" width="240" alt="SlopArmax Network screen"><br><sub>Network</sub></td>
    <td align="center"><img src="docs/screenshots/logs.jpg" width="240" alt="SlopArmax Logs screen"><br><sub>Logs</sub></td>
  </tr>
</table>

## Install

**Android** (arm64, Android 8.0 or newer): download the APK from the [latest release](https://github.com/korrb/armax-coin/releases/latest) and install it.

**Desktop:**

1. Download the zip for your system from the same page: `windows-amd64`, `linux-amd64`, `darwin-arm64` (Apple Silicon) or `darwin-amd64` (Intel Mac). `amd64` covers both Intel and AMD.
2. Extract the **whole** zip. The `bin` folder must stay next to the program.
3. Run `SlopArmax` and keep its window open. The app opens in your browser.

## Features

### Mining
- Pool (stratum) or solo mining, with a choice of CPU threads
- On Android: **Lite mode** (no wallet) from the start screen. Enter only a payout address; no recovery phrase or key is stored, and heat and battery limits stay on
- Live hashrate chart, accepted shares and logs
- Pool balance, block rewards and hashrate over 10 minutes, 1 hour and 24 hours

### Wallet
- Create or restore with a 24-word recovery phrase
- Send and receive, with a history of transactions and pool rewards
- Spendable balance on top (last synced value while the node is off), unpaid pool balance below
- Hold to confirm before removing a wallet
- On Android: QR code for receiving, custom fee and a MAX button

### Android extras
- Slows down when hot and pauses on low battery
- **Full power in background** (rooted phones only): keeps Android from freezing or restricting the miner
- App lock, screenshot blocking, and screen lock or biometrics before showing the phrase or sending

### Desktop extras
- **Full performance**: keeps the computer awake and, on Windows, stops background throttling

> [!NOTE]
> Converting tARMX to ARMX is **not available**. The button is only a placeholder.

## What is different from the original

The protocol, consensus, node, miner and wallet code are **not changed**. SlopArmax adds apps around them.

| | Upstream | This fork adds |
| --- | --- | --- |
| Node, miner, wallet tools | Yes | Same code |
| Desktop interface | `armgui` | A second, simpler app styled like the Android one |
| Android app | No | SlopArmax |
| Releases | Upstream binaries | APK and desktop zips on one page |

## Design

- One layout on every platform: **Home, History, Mining, Network, Logs**
- Orange by default, with 8 accent colors
- System, dark, light and AMOLED themes; wallpaper colors on Android 12+
- Animated page changes, sliding menu pill, rolling numbers and a circular theme switch (respects reduced motion on desktop)
- Landscape layout on Android: side menu and a two-column Mining page
- Indonesian, English, Spanish and Russian

## How it works

```mermaid
flowchart LR
    UI[SlopArmax app] --> Node[armcoind<br>local node]
    UI --> Miner[armminer]
    UI --> Wallet[armwallet / armsend]
    Node <--> Peers[Armax peers]
    Miner <-->|pool mode| Pool[Mining pool]
    Miner <-->|solo mode| Node
    Wallet --> Node
```

1. The app starts a **local node**, which connects to the testnet. It runs in pool and solo mode.
2. The **miner** tries hashes. In pool mode it sends shares to the pool; in solo mode it builds blocks through your node.
3. A **block** arrives about every 2 minutes. Solo pays you the whole reward when you find one, which may take long. A pool pays smaller amounts according to your shares.
4. Mining rewards need confirmations before you can spend them.

## Safety and warnings

> [!CAUTION]
> **Your recovery phrase is your wallet.** Write it on paper. Never send it to a pool, peer, website, support account or developer. Removing the wallet or uninstalling the app deletes it from the device.

- **Heat:** mining runs the CPU hard. Do not mine while charging, under a pillow or in a pocket. Turning off the temperature protection can damage the battery.
- **Temperature protection (Android):** one thread from 42 °C, pause from 45 °C. It depends on the phone reporting a temperature.
- **Desktop has no temperature monitoring.**
- **Root mode** changes how Android manages the app. Use it at your own risk.
- **Data and battery:** the local node uses mobile data, storage and power.
- **Unsigned desktop builds:** your system or antivirus may warn you.

## Recovery phrase and network connections

### Where the recovery phrase is stored

The app does not send your recovery phrase or private keys to any server.

- **Android:** encrypted (AES-256-GCM) with an Android Keystore key that needs your screen lock or biometrics, and kept in the app's private storage. Android backup is disabled. To send coins, the app builds a temporary encrypted keystore from the phrase and deletes it after the transaction.
- **Desktop:** `seed.enc` (AES-256-GCM, key derived from your wallet password with PBKDF2-SHA256) and the encrypted keystore `wallet.json`, both in `%AppData%\SlopArmax` (Windows), `~/.config/SlopArmax` (Linux) or `~/Library/Application Support/SlopArmax` (macOS).

Removing the wallet deletes it from the device, so write the phrase down first.

### What the app connects to

| Server | When | What is sent |
| --- | --- | --- |
| `testnet-seed1/2/3.armax-coin.cloud` and other Armax peers (P2P, port 19335) | While mining is on (the local node runs in both pool and solo mode) | Normal node traffic, including transactions you send |
| `pool.armax-coin.cloud:3333` (or the endpoint you set) | Pool mining | Wallet address, worker name, pool password. **Not encrypted** with the default endpoint |
| `https://pool.armax-coin.cloud/api/miner/<address>` | Pool mode, while the app is open | Wallet address |
| `api.github.com`, `avatars.githubusercontent.com` | Opening Settings (credits) | A request for two public profiles |

These servers can see your IP address. The explorer link opens only when you tap it. The node's RPC and the desktop interface listen on `127.0.0.1` only.

## Verify your download

Each release lists its source commit and ships `SHA256SUMS.txt`. Compare `sha256sum <file>` with it.

All Android releases since 0.4.0 are signed with this certificate (SHA-256):

```text
5493eb3dad64dc6304b9f7b4278280d23bfb933d2d2801b8256a323577c86906
```

Check an APK with `apksigner verify --print-certs <file>.apk`. A checksum alone does not prove who published a file.

It has not been confirmed that older `0.2.0` APKs used this certificate. If Android refuses the update, **back up your recovery phrase before uninstalling**.

For maintainers: see [`android/RELEASE_SIGNING.md`](android/RELEASE_SIGNING.md). Release builds fail without the official signing credentials; never publish debug-signed APKs or commit the keystore or passwords.

## Credits

- [armaxcoincore](https://github.com/armaxcoincore): Armaxcoin and the original repository
- [korrb](https://github.com/korrb): SlopArmax apps

## Upstream documentation

The original [Armaxcoin README](https://github.com/armaxcoincore/armax-coin#readme) covers the protocol, node, miner and wallet tools. A copy is below.

<details>
<summary><b>Show the upstream README</b></summary>
<br>

# Armaxcoin (`armax-coin`)

**Canonical Repository:** [github.com/armaxcoincore/armax-coin](https://github.com/armaxcoincore/armax-coin)  
**Current Release:** `v1.0.14` (Node Reliability & Fork Sync, P2P/TLS/RPC Hardening, Storage Size Reduction, Keystore v2 & Network-Aware Sends, Module-Boundary Refactors, ArmaxHash Vectors & Portability CI, Go `1.27.5`; Rolling Compatible with `v1.0.10`–`v1.0.13`)
**Go Module:** `github.com/armaxcoincore/armax-coin`

Armaxcoin is an open-source, experimental Layer-1 Proof-of-Work (PoW) cryptocurrency engineered for post-quantum transaction security (NIST FIPS 204, ML-DSA-65), accessibility, and high performance across commodity personal computers and ARM-based devices (Armbian, Raspberry Pi 4/5, Orange Pi).

> [!IMPORTANT]
> **ACTIVE TESTNET CONSENSUS FORKS (BLOCKS 13,293, 13,335 & 20,000):**
> - **Block 13,293 (v1.0.9 — Anti-Stall TEDR, Active):** Activates Testnet Anti-Stall Emergency Difficulty Adjustment (`AntiStallActivationHeight = 13293`). When the elapsed interval since the parent block exceeds **1,200 seconds (20 minutes)**, candidate blocks qualify for an emergency stall-breaker target (`Difficulty 3`) with Model 3 Synthetic Target Normalization (`720s` solve time, anchored to `lastNormalTarget`). Disabled in the provisional Mainnet staging profile (`-1`).
> - **Block 13,335 (v1.0.10 — Armax-ASERT-AW DAA, Active):** Activates the canonical integer `aserti3-2d` difficulty adjustment algorithm (`ASERTActivationHeight = 13335`), anchored to Block `#13,334` with Anti-Poisoning fallback (DA-03), 4-hour surge cap (`14400s`), TEDR Boost (`7200s`), and bounded drift cache pruning (`10,000 -> 2,048` entries).
> - **Block 20,000 (v1.0.11+ — Unified C6 + `TxBinaryV1`, Active):** Enforces the 10-minute maximum future block timestamp limit (**600 seconds**, paired with adaptive `5s` inherited-tip / `30s` local-clock miner safety margins) and canonical `TxBinaryV1` binary block/transaction size accounting (`BlockBinarySizeActivationHeight = 20000` on Testnet, `0` in locked provisional Mainnet staging), expanding 2 MB block capacity from 185 to **375 user ML-DSA-65 transactions**. `v1.0.14` introduces zero hard forks or activation-height changes (100% rolling-compatible with `v1.0.10`–`v1.0.13` on `ARMX-TESTNET-1`).
> 
> **Operator Guidance:** Public nodes, miners, and desktop wallet users running `v1.0.10`–`v1.0.13` can upgrade cleanly to **`v1.0.14`** at any time (read the [upgrade notes](docs/releases/v1.0.14.md#3-upgrading-from-v1013-to-v1014) first: keystores written by `v1.0.14` cannot be opened by older releases) while keeping server/miner clocks synchronized with NTP (`timedatectl set-ntp true` on Linux, `w32tm /resync` on Windows).

> [!NOTE]
> **PUBLIC TESTNET ENVIRONMENT & PROVISIONAL MAINNET LOCK:**
> Armaxcoin is currently operating strictly as Public Testnet software (`ARMX-TESTNET-1`). Testnet coins (`tARMX`) currently have **no market value or liquidity** and are **not an investment product**; however, verified community testnet mining rewards are planned for a future Mainnet migration program (preliminary ratio and eligibility terms are non-final and remain subject to governance ratification in [docs/governance/TREASURY_MIGRATION_PLAN.md](docs/governance/TREASURY_MIGRATION_PLAN.md)).
> Mainnet (`ARMX-MAINNET-1`) remains strictly locked (`core.MainnetLaunched = false`); invoking `-network mainnet` is rejected across all binaries. Values currently present in `MainnetProfile` represent a **provisional pre-launch staging configuration** for isolated local testing (`-local-mainnet`) and are **not** a finalized Mainnet launch baseline — all Mainnet parameters remain subject to revision prior to official Mainnet launch freeze after satisfying [docs/MAINNET_READINESS.md](docs/MAINNET_READINESS.md).

> [!WARNING]
> **PRELIMINARY NON-FINAL TREASURY SPLIT DISCLOSURE & RISKS:**
> Mainnet is locked and has not launched (`core.MainnetLaunched = false`). Source code preserves the 126,000,000 ARMX maximum supply, 60 ARMX initial reward, 1,050,000-block halving interval, 120-second target block time, and existing genesis (60 ARMX genesis coinbase burned to the canonical zero-payload address).
> Under the **preliminary, non-final** Two-Stage planning model (subject to revision and separate Founder approval), stability and readiness testing runs **first** on a separate private staging network (`0` real ARMX); public Mainnet (`ARMX-MAINNET-1`) then opens directly to all miners from **Block `#1`** with **zero premine** and **zero pre-public private mining**. Under this proposed `80% / 20%` block-subsidy split, Mainnet consensus rules on **Blocks `#1` through `#108,000`** (`~150` days at `120s` target spacing) split each `60 ARMX` block subsidy into **`48 ARMX` (`80%`) + `100%` of transaction fees to the miner** and **`12 ARMX` (`20%`) to the fixed protocol Treasury address** (`108,000 × 12 = 1,296,000 ARMX`, representing `~1.03%` of `126,000,000 ARMX` max supply and `~8.22%` of Year-1 theoretical issuance). From **Block `#108,001`** onward, the Treasury split ends permanently and miners receive the full **`60 ARMX` + fees** until the first halving (`#1,050,000`). Public mainnet opening: `TBA`; Treasury addresses, custody disclosures, and consensus rules would be published before launch; liquidity, custody, and bridge designs are **not finalized**.
> **Risks / Criticism:** Although zero blocks are mined privately before public opening, a temporary 20% protocol subsidy split across the first ~150 days reduces initial miner block subsidies (`48` vs `60 ARMX`) and requires implementing and independently reviewing dual-coinbase consensus rules before `core.MainnetLaunched` is enabled. This remains **preliminary / non-final** pending consensus implementation, independent security review, and Founder ratification. See [`docs/governance/TREASURY_MIGRATION_PLAN.md`](docs/governance/TREASURY_MIGRATION_PLAN.md) (`v1.3`) and [`docs/architecture/tokenomics/mining-accumulation-plan.md`](docs/architecture/tokenomics/mining-accumulation-plan.md).

---

## Authoritative Documentation Index

| Guide | Description |
|---|---|
| **[Release Notes (v1.0.14)](docs/releases/RELEASE_NOTES.md)** | Authoritative v1.0.14 testnet release notes: node reliability and fork sync, P2P/TLS/RPC hardening, storage size reduction, keystore v2, and ArmaxHash vectors |
| **[Changelog](CHANGELOG.md)** | Complete version history adhering to Keep a Changelog |
| **[Technical Whitepaper](docs/architecture/WHITEPAPER.md)** | Core system architecture, post-quantum signatures, consensus rules, and tokenomics |
| **[Treasury & Miner Migration Plan](docs/governance/TREASURY_MIGRATION_PLAN.md)** | Proposed Mainnet treasury governance, testnet miner compensation, liquidity reserves, and soak criteria |
| **[Open Testnet Guide](docs/TESTNET.md)** | Comprehensive testnet guide: 1-click GUI (`armgui`), syncing, mining, CLI usage, multi-node setups, and troubleshooting |
| **[CPU Mining Guide](docs/MINING_GUIDE.md)** | Solo and Stratum (`tcp://`/`ssl://`) CPU mining with `armminer` and `armgui`, thread tuning, and active consensus rules |
| **[Node Operations Guide](docs/NODE_OPERATIONS.md)** | Running full nodes, seed nodes, systemd deployment, TLS 1.3, and TOFU certificate security |
| **[Consensus & Network Specification](docs/CONSENSUS_AND_NETWORK.md)** | Detailed mathematical specifications for Armax-ASERT-AW, LWMA-1, ArmaxHash v2, ML-DSA-65, and reorg limits |
| **[Build Guide & Reproducible Binaries](docs/BUILD.md)** | Compiling from source across Linux, Windows, and macOS ARM64 with reproducible build instructions |
| **[Release Engineering & QA Checklist](docs/RELEASE.md)** | Versioning standards, reproducible builds, SHA-256 verification, and pre-tagging QA checklist |
| **[Mainnet Readiness Gate](docs/MAINNET_READINESS.md)** | Security evaluation, code freeze requirements, and mainnet unlock criteria |
| **[Security Policy & Disclosures](SECURITY.md)** | Threat model, responsible disclosure procedures, and known limitations |
| **[Architecture Documentation](docs/architecture/README.md)** | Taxonomy of architectural designs, consensus proposals, and implementation boundaries |
| **[Contribution Guidelines](CONTRIBUTING.md)** | Contributor workflows, coding standards, Conventional Commits, and test requirements |
| **[Code of Conduct](CODE_OF_CONDUCT.md)** | Community standards and enforcement guidelines |
| **[Contributors](docs/community/CONTRIBUTORS.md)** | List of project contributors recognized across Git history |
| **[Development Support](SUPPORT.md)** | Voluntary contribution addresses and developer contact information |

---

## Core Network & Consensus Parameters

| Parameter | Testnet (`ARMX-TESTNET-1`) | Mainnet (`ARMX-MAINNET-1` — Locked Provisional Staging) |
|---|---|---|
| **Launch Status** | **Active Public Testnet** | **Locked (`core.MainnetLaunched = false`); Provisional & Subject to Change** |
| **Target Block Time** | 120 seconds (2 minutes) | 120 seconds (2 minutes) |
| **Difficulty Adjustment** | Armax-ASERT-AW (Block #13,335+; $\tau = 3600\text{s}$, 4h Surge Cap, TEDR Boost) | *Provisional Staging:* Armax-ASERT-AW (Block #1+; $\tau = 3600\text{s}$, 4h Surge Cap; TEDR disabled) |
| **Proof-of-Work Algorithm** | ArmaxHash v2 (BLAKE2b Stream-Fast, $H \ge 2500$); Historical: v1 & SHA-256d | *Provisional Staging:* ArmaxHash v2 (Block #1+); Immutable Genesis #0: SHA-256d |
| **Digital Signatures** | NIST FIPS 204 ML-DSA-65 (Quantum-Safe) | NIST FIPS 204 ML-DSA-65 (Quantum-Safe) |
| **Address Encoding** | BIP-173 Bech32 (`armx1...`, 63 characters) | BIP-173 Bech32 (`armx1...`, 63 characters) |
| **Initial Block Subsidy** | 60 tARMX (coinbase at index 0) | 60 ARMX (coinbase at index 0) |
| **Halving Interval** | Every 1,050,000 blocks (~4 years) | Every 1,050,000 blocks (~4 years) |
| **Maximum Supply Cap** | 126,000,000 tARMX | 126,000,000 ARMX |
| **Coinbase Maturity** | **10 confirmations** | *Provisional:* **100 confirmations** |
| **Max Reorg Depth** | 720 blocks (`MaxReorganizationDepth`) | *Provisional:* 720 blocks (`MaxReorganizationDepth`) |
| **Block Size / Tx Limit** | MaxBlockSize = 2 MB, MaxTxSize = 20 KB, 1,000 txs/block (`TxBinaryV1` at #20,000 -> 375 user txs) | *Provisional Staging:* MaxBlockSize = 2 MB, MaxTxSize = 20 KB, 1,000 txs/block (`TxBinaryV1`, C1/C2 & C6 `+600s`) |
| **P2P Gossip Port** | `19335` (TCP, TLS 1.3 with TOFU) | `19334` (TCP, TLS 1.3 with TOFU) |
| **JSON-RPC Port** | `127.0.0.1:19333` (Strictly Loopback) | `127.0.0.1:19332` (Strictly Loopback) |
| **Public Seed Nodes** | `testnet-seed1.armax-coin.cloud:19335`<br>`testnet-seed2.armax-coin.cloud:19335`<br>`testnet-seed3.armax-coin.cloud:19335` | TBA prior to mainnet launch freeze |

---

## Quickstart: Running on Public Testnet

All binaries default to the active testnet profile (`ARMX-TESTNET-1`).

### 1. Download & Verify Release Artifacts

Pre-compiled binaries and signatures are published on [GitHub Releases](https://github.com/armaxcoincore/armax-coin/releases/tag/v1.0.14) (the newest release is always at [`releases/latest`](https://github.com/armaxcoincore/armax-coin/releases/latest); file names include the version):

```bash
# On Linux / ARM64:
curl -LO https://github.com/armaxcoincore/armax-coin/releases/download/v1.0.14/armax-v1.0.14-linux-amd64.tar.gz
curl -LO https://github.com/armaxcoincore/armax-coin/releases/download/v1.0.14/SHA256SUMS
curl -LO https://github.com/armaxcoincore/armax-coin/releases/download/v1.0.14/SHA256SUMS.asc
curl -LO https://github.com/armaxcoincore/armax-coin/releases/download/v1.0.14/ARMAX-PGP-KEY.asc

# 1. Import official release key & verify fingerprint (C857E67F3FC63BE35125C3D32ACE863ED4BF1460):
gpg --import ARMAX-PGP-KEY.asc
gpg --fingerprint dev@armax-coin.cloud

# 2. Verify detached signature on SHA256SUMS:
gpg --verify SHA256SUMS.asc SHA256SUMS

# 3. Verify archive checksum:
sha256sum --check --ignore-missing SHA256SUMS

# Extract archive:
tar -xzf armax-v1.0.14-linux-amd64.tar.gz
chmod +x armcoind armminer armsend armwallet armgui
```

On Windows (PowerShell):
```powershell
# Verify SHA-256 checksum:
Get-FileHash -Algorithm SHA256 .\armax-v1.0.14-windows-amd64.zip
Get-Content .\SHA256SUMS | Select-String "armax-v1.0.14-windows-amd64.zip"
```

### 2. Launch the Desktop Wallet (`armgui`) or Full Node Daemon (`armcoind`)

**1-Click Desktop Wallet GUI v2 (`armgui`):** Double-click `armgui.exe` on Windows (native WebView2 window with **Minimize to System Tray**, Multi-Wallet switcher, and **CPU Miner** tab featuring `"Waiting for Sync"` pre-sync protection) or run `./armgui` on Linux/WSL/macOS (automatically falls back to `~/.config/ArmaxCoin` and opens your browser). When no local daemon is running, `armgui` starts an embedded testnet node automatically.

For headless servers, start `armcoind` directly:

```bash
# Linux / macOS / ARM64
./armcoind

# Windows
.\armcoind.exe
```
The daemon connects to public seed nodes, initiates chunked IBD, and binds RPC strictly to `127.0.0.1:19333`.

### 3. Create a Quantum-Safe Keystore

```bash
# Create a new wallet keystore (-file is primary; -wallet is an alias):
./armwallet -create -file my_testnet_wallet.json

# Display recipient address (armx1...):
./armwallet -address -file my_testnet_wallet.json
```
> [!TIP]
> Record your 24-word recovery phrase on paper. Keystores are encrypted via Argon2id + AES-256-GCM with `0600` permissions; the keystore passphrase must be at least 12 characters. To restore safely without process-table exposure, always use `./armwallet -restore-interactive`.

### 4. Start Mining Testnet Blocks

```bash
# Option A: Standalone multi-threaded CPU miner (solo against local armcoind):
./armminer -miner <YOUR_ARMX_ADDRESS> -threads 4

# Option B: Encrypted Stratum TLS pool client:
./armminer -pool stratum+ssl://pool.example.com:3443 -user <YOUR_ARMX_ADDRESS>.worker1 -pass x -threads 4

# Option C: Internal daemon background mining (or use the CPU Miner tab in armgui):
./armcoind -mine -miningthreads 4 -miner <YOUR_ARMX_ADDRESS>
```

### 5. Check Balance & Send Transactions

```bash
# Query balance from the daemon:
./armwallet -balance <YOUR_ARMX_ADDRESS>

# Send testnet coins (transfer 10 tARMX; -wallet is primary on armsend):
./armsend -to <RECIPIENT_ADDRESS> -amount 10 -wallet my_testnet_wallet.json
```
Newly mined block rewards require **10 confirmations** on Testnet (100 on Mainnet) before becoming spendable. For complete command syntax and options, see [`docs/TESTNET.md`](docs/TESTNET.md), [`docs/MINING_GUIDE.md`](docs/MINING_GUIDE.md), and [`docs/NODE_OPERATIONS.md`](docs/NODE_OPERATIONS.md).

---

## Known Limitations & Threat Model Summary

- **P2P Transport Security:** Traffic is encrypted with TLS 1.3 using a persistent, self-signed ECDSA P-256 node identity (`p2ptls.pem`). TOFU pins remote certificate public-key fingerprints after first contact; initial contact remains vulnerable to an active man-in-the-middle unless fingerprints are distributed out-of-band.
- **Quantum Preimage Security:** Transaction signatures use NIST FIPS 204 ML-DSA-65 (resistant to Shor's algorithm). PoW hashing (historical SHA-256d and active BLAKE2b ArmaxHash v2) is subject only to quadratic speedup under Grover's algorithm (~128 bits post-quantum security).
- **Early Network Centralization:** Testnet hashrate is modest, leaving early chains susceptible to transient 51% reorganizations bounded by `MaxReorganizationDepth = 720`.
- **Hardware Requirements:** ML-DSA-65 modular polynomial arithmetic introduces measurable verification latency on low-power ARM devices. Compiling from source requires Go 1.27 or higher (`crypto/mldsa`).
- For full security disclosures and vulnerability reporting procedures, see [`SECURITY.md`](SECURITY.md).

---

## Get Involved & Contributing

**Armaxcoin is an open-source community project.** See something that can be improved? Join the discussion, report it, or send a Pull Request.

- **Open Participation:** Anyone can ask questions, report bugs, run a node or miner, test releases, improve documentation, or submit code via forks and Pull Requests — **no GitHub Organization membership or formal appointment is required**.
- **Contribution Guide:** Read [`CONTRIBUTING.md`](CONTRIBUTING.md) for our lightweight workflow, proportionally scoped review guidelines, Go build/test commands, and DCO (`Signed-off-by`) requirements, and please follow our [`CODE_OF_CONDUCT.md`](CODE_OF_CONDUCT.md).
- **Bug Reports & Feature Ideas:** Use [GitHub Issues](https://github.com/armaxcoincore/armax-coin/issues) (or Discussions for larger protocol ideas). For security vulnerabilities, **always** report privately as described in [`SECURITY.md`](SECURITY.md).

---

## License & Support

Armaxcoin is released under the [MIT License](LICENSE).

- **Official Release Signing Key:** PGP Fingerprint `C857E67F3FC63BE35125C3D32ACE863ED4BF1460`
- **Developer Contact:** `dev@armax-coin.cloud`
- **Voluntary Project Support:** See [`SUPPORT.md`](SUPPORT.md) for official development contribution addresses.

</details>
