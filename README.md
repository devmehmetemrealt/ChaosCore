# ChaosCore 2.0.0 — CHAOS SMP

Paper 1.21.8 / Java 21 / SQLite. Build with `mvn clean verify`.

## Important authentication note
The built-in `/register` and `/login` password gate is intended for **offline-mode (cracked) servers only**. On online-mode servers, Mojang/Microsoft session authentication already protects player identity; set `auth.enabled: false`. Do not switch `online-mode` off just to use this plugin without understanding the security consequences. Use a proxy/firewall and a secure server configuration.

Passwords are hashed with PBKDF2-HMAC-SHA256 (120,000 iterations, random 16-byte salt); plaintext passwords are not stored. This is a basic authentication module, not a replacement for a dedicated, security-audited auth plugin. Keep regular database backups.

## Included
- `/register`, `/login`, `/changepassword`; pre-login movement, chat, interaction, damage, item-drop and command restrictions; login timeout.
- Configurable TAB header/footer, rank prefix, sidebar scoreboard and rank nametags.
- Welcome titles/sounds and first-join inventory menu.
- SQLite groups, per-player permission nodes, internal balance, `/bal`, `/pay`, `/eco`.
- `/pv`, `/msg`, `/r`, spawn, homes.
- `/chaos panel`, `/chaos reload`, `/chaos setgroup`, `/chaos prefix`, `/chaos tab`, `/chaos scoreboard`.
- Moderation: `/fly`, `/vanish`, `/heal`, `/feed`, `/gm`, `/invsee`, `/enderchest`, `/broadcast`, `/staffchat`, `/freeze`, `/clearchat`, `/chatlock`.
- Tab completion for main subcommands, player names, groups, gamemodes, economy actions and PV pages.
- GitHub Actions build artifact.

## Setup
1. Ensure Java 21.
2. Upload the repository to GitHub.
3. GitHub Actions builds `target/ChaosCore.jar` on push/PR.
4. Put the JAR in `plugins/`, start Paper once, then edit `plugins/ChaosCore/config.yml`.
5. For offline-mode authentication, set `online-mode=false` in `server.properties`, understand the security tradeoffs, use a properly protected network/proxy, and keep `auth.enabled=true`. For online-mode, set `auth.enabled=false`.
6. Run `/setspawn` in the desired spawn location.

## Notes / next iteration
This is a feature-rich development baseline, not a claim of DonutSMP parity. Test on a staging server before production. GUI buttons for several panel categories, full permission inheritance/contexts/wildcards, packet-level tab animations, cross-server proxy sync, anti-bot/rate limiting, and audited inventory serialization are follow-up work.
