# OptHardcore

Opt-in hardcore mode for Paper servers. Players choose to start a hardcore
run, pick a difficulty tier, and lose **everything** when they die - but
nobody is forced into it. The rest of the server keeps playing normal
survival.

Built for servers that want hardcore as a **side mode**, not a server-wide
constraint.

---

## What it does

- **Opt-in via `/hardcore`** - players walk through a sign-up GUI that
  explains the rules, picks a tier (HARD, INSANE, or CUSTOM), and gates the
  enable button behind a read delay so nobody dies to a misclick.
- **Death wipes everything** - inventory, ender chest, claims, balance,
  pets, shops, Essentials homes, all wiped through a chain of pluggable
  `BackupHandler`s. Each handler self-detects its plugin via Vault /
  plugin manager and skips quietly if absent.
- **Backups are restorable** - admins can `/hardcoreadmin restore <player>
  [backup]` to undo a death (or a wrongly-wiped player). Backups are kept
  per-player with a configurable retention.
- **Memorial board** - every death is logged with tier, days survived,
  and location. Disqualified players (cheating, abandoned, rule break)
  get a separate marker so the memorial doesn't double as a hall of shame.
- **Inactivity sweep** - players who stop logging in for 7 days (configurable)
  are automatically removed from the active leaderboard and recorded as
  abandoned. Sweep runs at boot and every 6 hours.
- **Optional bans** - death, disqualification, or inactivity can each
  trigger a temporary or permanent ban. Backend chain: LiteBans →
  EssentialsX → vanilla Bukkit ban list. Off by default.
- **Tier penalties** - HARD has stricter hunger and damage; INSANE doubles
  down with no natural regen. CUSTOM lets players mix-and-match modifiers.
- **Hardcore hearts client-side** - reflective NMS injection flips the
  hardcore-rendering flag per-player so HARDCORE players see the spiked
  hearts without the world being hardcore. Falls back gracefully on
  unsupported Paper builds.
- **Stats JSON endpoint** - embedded HTTP server exposes active /
  memorial / inactivity data at `GET /hardcore/stats` for your website.
- **PlaceholderAPI** - `%hardcore_status%`, `%hardcore_tier%`,
  `%hardcore_days%`, etc. for chat formatters and TAB.

---

## Quick start

1. Drop `OptHardcore-<version>.jar` into `plugins/`.
2. Restart.
3. Players run `/hardcore` to open the sign-up GUI.
4. Admins use `/hardcoreadmin` for restore / top / disqualify / wipeall.

No required dependencies. Vault, EssentialsX, LuckPerms, PlaceholderAPI,
LiteBans, and ProtocolLib are all soft-deps - if loaded, they integrate
automatically.

---

## Commands

| Command | Description |
| --- | --- |
| `/hardcore` | Open the sign-up GUI / show status |
| `/hardcore pvp <on\|off>` | Toggle hardcore PvP setting |
| `/hardcoreadmin top` | Active + memorial leaderboard |
| `/hardcoreadmin restore <player> [backup]` | Restore from a backup snapshot |
| `/hardcoreadmin listbackups <player>` | List a player's available backups |
| `/hardcoreadmin resetcooldown <player>` | Clear post-death sign-up cooldown |
| `/hardcoreadmin checkinactive` | Force inactivity sweep |
| `/hardcoreadmin disqualify <player> [reason]` | Move to memorial + optional ban |
| `/hardcoreadmin export` | Force-rewrite `stats.json` |
| `/hardcoreadmin reload` | Reload config |
| `/hardcoreadmin wipeall confirm` | **Destructive** - clear all data |

---

## Ban configuration

All ban triggers are off by default. Enable per-trigger in `config.yml`:

```yaml
bans:
  backend: auto              # auto | litebans | essentials | vanilla
  on-death:
    enabled: false
    duration-hours:
      default: 24
      hard: 24
      insane: 72
      custom: 24
    reason: "Hardcore death - temporary ban for {hours}h"
  on-disqualify:
    enabled: false
    permanent: true
    duration-hours: 168
    reason: "Disqualified from hardcore: {why}"
  on-inactivity:
    enabled: false
    duration-hours: 24
    reason: "Inactive {days}d - slot reclaimed"
```

- **`auto`** detects LiteBans → EssentialsX → vanilla, in that order.
- **`{hours}`, `{days}`, `{why}`** placeholders are substituted at ban time.
- Vanilla path uses `OfflinePlayer.banPlayer()` and supports temp + perm.
- LiteBans / EssentialsX paths dispatch the appropriate console command so
  bans show up in the right ban-records UI.

---

## Build

```bash
mvn clean package
```

Output: `target/OptHardcore-<version>.jar`. Java 21, Paper 1.21+.

---

## License

MIT. See [LICENSE](LICENSE).
