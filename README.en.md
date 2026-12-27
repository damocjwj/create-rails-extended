# Create: Rails Extended
**More track angles. Familiar Create building.**

[简体中文](README.md) · [Download](https://github.com/damocjwj/create-rails-extended/releases/latest) · [Player guide](docs/en/guide.md) · [Gallery](docs/en/gallery.md) · [FAQ](docs/en/faq.md) · [Report a problem](https://github.com/damocjwj/create-rails-extended/issues)

![Actual gameplay showing angled straights, a curved approach and a horizontal crossing](docs/images/showcase/banner-en.png)

Create: Rails Extended is a **Minecraft 1.21.1 / NeoForge** add-on for Create. Use familiar track items to build **20 in-plane straight-track directions**, **3D spatial railways across floors, walls, and ceilings**, smoothly connected curves and twists, and crossings integrated into Create signal sections.

No extra planner or separate track tool: place a short node on a floor, wall or ceiling, extend a straight, then connect it to another angle or surface.

**0.1.15** adds 3D spatial wall and ceiling railways, cross-plane 3D curves and helices, continuous multi-span tangent and Hermite twist-rate smoothing, twist-adaptive curve rendering, 3D train/passenger camera roll with seated control interaction, 3D schematics, station assembly guards, and improved optional Steam 'n' Rails 0.2.1 compatibility. [Read the release notes](docs/releases/0.1.15.md).

## What does it add?

- **More flexible layouts:** 1:2, 1:3, 3:4 and 1:6 ratios, with rotated and mirrored variants. Together with Create's stock directions, there are 20 undirected axes.
- **3D spatial railways and continuous smoothing:** place all 20 undirected axes across floors, walls and ceilings, link cross-plane 3D curves, inner/outer helices and axial twists with automatic multi-span smoothing, render-only twist-adaptive helical chords, 3D train poses, gimbal-lock-free passenger camera roll and seated control interaction.
- **Familiar controls:** ordinary Create track items, two-point connections, green connection previews and Ctrl for smoother turns.
- **Small starts, connected straights:** an isolated node is one block long. Connected neighbors extend only on the connected side.
- **Automatic or precise angles:** turn your view for automatic selection, or hold Alt and scroll to lock a direction.
- **Plane-aware angle HUD:** horizontal angle on floors, and attached face plus in-plane angle on walls and ceilings, with signed ratio and selection mode.
- **In-plane crossings and 3D signal conflicts:** multiple in-plane directions can occupy one block on any of the six faces. Crossing lines remain separate routes (changing routes requires a real curve), and 3D carriage-envelope conflicts feed into Create signal sections.
- **Existing building workflows:** copy complete connections with Create schematics, horizontal and full 3D X/Y/Z rotation, mirroring and the Schematicannon. Optional Jade integration shows saved track names and icons on both ground and spatial nodes.
- **Optional Steam 'n' Rails styles:** adaptations for wide/narrow gauge, monorail and phantom track in the tested 0.2.1 port across added angles, spatial planes and twisted curves, with initial right-click flash prevention. Previews follow upstream behavior.

Useful for shallow-angle straight routes, differently aligned station approaches, more crossing layouts, wall/ceiling climbs, 3D helices and continuous axial twists. This is not a promise of higher FPS, unrestricted curves or universal compatibility.

![Four new ratio families alongside original orthogonal and 45-degree references](docs/images/showcase/02-angles-en.png)

The smaller angles are **9.462° (1:6), 18.435° (1:3), 26.565° (1:2) and 36.870° (3:4)**. The 20 axes include original directions and rotated/mirrored variants—not arbitrary angles.

## Requirements

| Component | Requirement and tested range |
| --- | --- |
| Minecraft | 1.21.1 |
| Loader | NeoForge; this add-on requires 21.1.219 or newer |
| Required mod | [Create](https://modrinth.com/mod/create), at least 6.0.10 and below 6.1.0; tested with 6.0.10 |
| Optional mod | [Steam 'n' Rails 1.21.1 community port](https://github.com/Porters-of-Railways/Railway-1.21.1), tested with 0.2.1 on NeoForge 21.1.234 |
| Optional information display | Jade 15.10.6; coexistence with Jade Addons 6.0.1 checked |
| Client and server | Install this add-on on both, using matching versions |

1. Back up your world and install compatible NeoForge and Create versions.
2. Download **create-rails-extended-0.1.15.jar** from [Releases](https://github.com/damocjwj/create-rails-extended/releases/latest) and put it in your instance's mods folder.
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
7. **Build on walls and ceilings:** aim at the side or underside of a solid non-track block to place spatial nodes, then connect cross-plane curves, helices or continuously smoothed twists (see [3D spatial railways](docs/en/guide.md#3d-spatial-railways)).

There is no extra ghost model before selecting a start; use the angle HUD. The [guide](docs/en/guide.md) explains targets, controls and material costs in detail.

![Three stages from the same camera: short node A, A—B, then A—B—C](docs/images/showcase/03-growth-en.png)

These panels show different moments from one camera. Same-angle neighbors extend toward each other when connected; a curve does not stretch the short node's outer end. [See the actual HUD and green preview](docs/en/gallery.md#angle-selection-and-connection-preview).

### What does it cost in survival?

Each new short node costs **one matching track item**. A new straight link between adjacent nodes costs extra:

| Ratio | New straight link | Extend an existing node one unit: node + link |
| --- | ---: | ---: |
| 1:2 | 1 | 2 |
| 1:3 | 2 | 3 |
| 3:4 | 4 | 5 |
| 1:6 | 5 | 6 |

A fresh 1:2 A—B costs **3 tracks**; A—B—C costs **5**. Existing matching nodes and links are not charged again. Stock track, curves and paving retain their upstream rules. [Full costs and refunds](docs/en/guide.md#survival-material-costs).

## A crossing is not a switch

![Two horizontal crossing examples, at a shared node and between nodes](docs/images/showcase/05-crossings-en.png)

*Crossings can lie at or between nodes; neither automatically creates a route change. A static picture is not a live signaling test.*

A multi-axis junction cannot be selected as a connection start. Place signals, observers and scheduled station stops on single-line unsmoothed segments (including on walls and ceilings). **Train assembly and disassembly require a flat, unsmoothed, single-line cardinal (X/Z) ground track**, and disassembly is blocked while any carriage occupies a spatial segment. Protection depends on correct signaling: **an unsignaled crossing is not automatically collision-proof**.

## Schematics and optional compatibility

- **Copy a railway:** include both endpoint nodes of every connection you want to keep. Incomplete links are not copied, and the copy does not attach to lines outside the selection. Horizontal and full 3D X/Y/Z rotation, mirroring, creative printing and the Schematicannon are supported, preserving spatial anchors, smoothed curves and twist rates. [Schematic guide](docs/en/guide.md#copying-schematics).
- **Steam 'n' Rails:** use the corresponding item for added angles, spatial planes and twisted curves while retaining its material and style (without the initial Andesite flash). Different gauges do not gain automatic transitions. [Standard, wide, narrow and monorail photographs](docs/en/gallery.md#optional-steam-n-rails-styles).
- **Jade:** single-material ground and spatial nodes use their track name/icon; mixed-material crossings show Generic Crossing. The real source and registry identity remain unchanged. [Jade details](docs/en/guide.md#jade-names-and-icons-optional).

## Current release and limitations

Version 0.1.15 expands the 20-axis railway with 3D spatial wall/ceiling tracks, RMF and Hermite continuous twist smoothing, twist-adaptive curve sub-segmentation, 3D passenger camera roll and seated control interaction, station/disassembly guards, and full optional Steam 'n' Rails 0.2.1 compatibility (including right-click flash prevention). It retains the 0.1.13 schematic/Jade improvements and 0.1.14 hit-shape caching and native particle handling. Updating from 0.1.12–0.1.14 requires no rebuilding of existing ground tracks; back up first. Worlds containing spatial tracks require 0.1.15+.

Release 0.1.15 passed **77 unit tests and 80 NeoForge GameTests** covering geometry, RMF/Hermite twist symmetry, twist-adaptive rendering, inner/outer helices with trains, 3D schematic transforms, multi-span smoothing/undo, station guards and track styles, though a full release does not mean every scenario has been verified:

- Font/resource reloads have previously caused intermittent text problems. They did not recur in this round, but the underlying cause is not declared fixed.
- The gallery photographs (captured on the 0.1.14 ground scenes) show the real locked HUD and server acknowledgement. Automated capture does not replace physical Alt/scroll testing; complete input validation remains unfinished.
- Large-scale multiplayer and complex scheduled driving or chained-signal operations have not been comprehensively validated.
- Track casings, decorative slabs and unlisted third-party track styles are not promised compatible.

Read the [FAQ](docs/en/faq.md) or open an [issue](https://github.com/damocjwj/create-rails-extended/issues) with versions, reproduction steps and screenshots.

## License and acknowledgments

Project source is licensed under the [Mozilla Public License 2.0](LICENSE). Each release links to its corresponding source tag.

Thanks to [Create](https://github.com/Creators-of-Create/Create), [Steam 'n' Rails](https://github.com/Layers-of-Railways/Railway) and the [1.21.1 port maintainers](https://github.com/Porters-of-Railways/Railway-1.21.1). This is an independent community add-on, not an official product of those projects or Minecraft. Upstream code and artwork retain their respective rights; see [third-party notices](THIRD_PARTY_NOTICES.md).
