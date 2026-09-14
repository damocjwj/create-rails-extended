# Create: Rails Extended
### 机械动力：轨道拓展

**Take your Create railway beyond cardinal and 45° directions.**

[简体中文](README.md) · [Download](https://github.com/damocjwj/create-rails-extended/releases/latest) · [Player guide](docs/en/guide.md) · [FAQ](docs/en/faq.md) · [Report a problem](https://github.com/damocjwj/create-rails-extended/issues)

Create: Rails Extended is a **Minecraft 1.21.1 / NeoForge** add-on for Create. Use familiar track items to build more straight-track angles, connect curves and incorporate crossings into Create signal sections.

No extra planner or separate track tool: place a short node, extend an angled straight, then connect it to your existing railway.

**0.1.13** improves [schematic copying and Jade identification](docs/en/guide.md#copying-schematics-0113), fixes structure-mirroring edge cases, and streamlines track picking and placement plans. [Read the release notes](docs/releases/0.1.13.md).

![Angled straight tracks automatically extended between connected nodes](docs/images/straight-track.png)

*Actual gameplay: adjacent nodes at the same angle extend to fill the straight connection between them.*

## What does it add?

- **More flexible layouts:** 1:2, 1:3, 3:4 and 1:6 ratios, with rotated and mirrored variants. Together with Create's stock directions, there are 20 undirected axes.
- **Familiar controls:** ordinary Create track items, two-point connections, green connection previews and Ctrl for smoother turns.
- **Small starts, connected straights:** an isolated node is one block long. Connected neighbors extend only on the connected side.
- **Automatic or precise angles:** turn your view for automatic selection, or hold Alt and scroll to lock a direction.
- **A useful angle HUD:** actual horizontal angle, signed direction ratio and selection mode for both stock and added angles.
- **Level crossings:** multiple horizontal directions can occupy one block. Crossing lines remain separate routes; changing routes requires a real connecting curve.
- **Optional Steam 'n' Rails styles:** adaptations for wide/narrow gauge, monorail and phantom track in the tested 0.2.1 port described below. Models follow their materials; previews follow upstream behavior.

Useful for shallow-angle straight routes, differently aligned station approaches and more crossing layouts. This is not a promise of higher FPS, unrestricted curves or universal compatibility.

## Requirements

| Component | Requirement and tested range |
| --- | --- |
| Minecraft | 1.21.1 |
| Loader | NeoForge; this add-on requires 21.1.219 or newer |
| Required mod | [Create](https://modrinth.com/mod/create), at least 6.0.10 and below 6.1.0; tested with 6.0.10 |
| Optional mod | [Steam 'n' Rails 1.21.1 community port](https://github.com/Porters-of-Railways/Railway-1.21.1), tested with 0.2.1 on NeoForge 21.1.234 |
| Client and server | Install this add-on on both, using matching versions |

1. Back up your world and install compatible NeoForge and Create versions.
2. Download **create-rails-extended-0.1.13.jar** from [Releases](https://github.com/damocjwj/create-rails-extended/releases/latest) and put it in your instance's mods folder.
3. Remove the previous add-on JAR to avoid duplicates. GitHub's source-code ZIP is not the installable mod.
4. Start the game and hold a normal Create track item.

The filename and branding changed, but this is the same mod internally. Updating from More Rail Angle 0.1.11.1 does not require rebuilding tracks. See [updating and backups](docs/en/guide.md#updating-and-backups) for older versions.

## Your first track

1. **Place a start:** hold track and look in the desired direction. When the HUD shows an added angle, right-click an empty location to place a short node.
2. **Extend a straight:** right-click an existing single-line node, aim farther away at the same angle, then confirm a valid preview.
3. **Make a turn:** select a start, then choose another target angle or point at an existing track. Create calculates the connection.
4. **Choose precisely:** with a valid target, hold left Alt and scroll. Release Alt to return to automatic selection.
5. **Smooth the curve:** hold the sprint key, left Ctrl by default, during a connection preview.
6. **Clear the start:** use Create's sneak-right-click selection clearing.

There is no extra ghost model before selecting a start; use the angle HUD. The [guide](docs/en/guide.md) explains targets, controls and material costs in detail.

![Actual horizontal angle and signed direction shown in the HUD](docs/images/angle-hud.png)

*The Chinese-language gameplay screenshot shows the same HUD available in English: horizontal angle, +2:+1 direction and automatic mode.*

## A crossing is not a switch

![Several horizontal lines crossing](docs/images/crossing.png)

*Actual gameplay: lines may cross, but a crossing alone does not let a train turn onto another route.*

A multi-axis junction cannot be selected as a connection start. Select a single-line segment before or after the crossing, and place signals and stations on single-line segments too. Protection depends on correct signaling: **an unsignaled crossing is not automatically collision-proof**.

## Current release and limitations

Version 0.1.13 improves schematic materials, connections, rotation and mirroring, and displays material-aware names and icons in Jade. Picking and placement plans do less redundant work; previews still follow Create / Steam 'n' Rails, without a claim of overall FPS improvement. Short nodes, straight growth, curve ports and material rules are unchanged. Updating from 0.1.12 requires no track rebuilding.

A full release does not mean every scenario has been verified:

- Font/resource reloads have previously caused intermittent text problems. They did not recur in this round, but the underlying cause is not declared fixed.
- Alt selection is implemented, but complete physical keyboard/scroll testing in this round was blocked by window-focus limitations in the test environment.
- Real multiplayer, complete train assembly, scheduled driving and chained-signal operations have not been comprehensively validated.
- Track casings, decorative slabs and unlisted third-party track styles are not promised compatible.

Read the [FAQ](docs/en/faq.md) or open an [issue](https://github.com/damocjwj/create-rails-extended/issues) with versions, reproduction steps and screenshots.

## License and acknowledgments

Project source is licensed under the [Mozilla Public License 2.0](LICENSE). Each release links to its corresponding source tag.

Thanks to [Create](https://github.com/Creators-of-Create/Create), [Steam 'n' Rails](https://github.com/Layers-of-Railways/Railway) and the [1.21.1 port maintainers](https://github.com/Porters-of-Railways/Railway-1.21.1). This is an independent community add-on, not an official product of those projects or Minecraft. Upstream code and artwork retain their respective rights; see [third-party notices](THIRD_PARTY_NOTICES.md).
