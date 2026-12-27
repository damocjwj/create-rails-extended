# Player guide

[Home](../../README.en.md) · [简体中文](../zh-CN/guide.md) · [Gallery](gallery.md) · [FAQ](faq.md)

This guide covers **Create: Rails Extended 0.1.15**. Your tool is a normal Create track item; no extra planner is required.

[Installation](#installation-and-preparation) · [First track](#placing-your-first-track) · [Controls](#angles-and-controls) · [Costs](#survival-material-costs) · [Signals](#crossings-branches-and-signals) · [3D spatial](#3d-spatial-railways) · [Schematics](#copying-schematics) · [Jade](#jade-names-and-icons-optional) · [Updating](#updating-and-backups)

## Installation and preparation

Use Minecraft 1.21.1, NeoForge 21.1.219 or newer, and Create 6.0.10, the version actually tested. The allowed Create range is at least 6.0.10 and below 6.1.0; this does not mean every version in that range has been tested.

For optional track styles, install the [Steam 'n' Rails 1.21.1 community port](https://github.com/Porters-of-Railways/Railway-1.21.1). The tested port version is 0.2.1 on NeoForge 21.1.234. Meet that mod's own dependencies as well.

Get the JAR from [Releases](https://github.com/damocjwj/create-rails-extended/releases/latest), then place it in your instance's mods folder. Multiplayer clients and the server need matching add-on versions. Practice in a world copy or a creative test area first.

## Understanding short nodes

An isolated added-angle node is one block long, not a complete integer step. Adjacent same-angle node centers are one integer-ratio step apart. Once connected, their models extend toward one another.

- Place A alone: you get a short track A.
- Connect A to adjacent B: you get A—B.
- Continue to C: you get A—B—C.
- Remove B: A and C retract on the side that faced B, and the route breaks.

Extension occurs only on a side with a straight connection. A curve does not stretch the short node's outer end. Building the straight or the curve first should not move an established curve junction.

![Fixed-camera sequence showing A growing into A—B and A—B—C](../images/showcase/03-growth-en.png)

*Three actual stages at different moments, not one indivisible long track node.*

## Placing your first track

1. Hold a Create track item in your main hand and aim at a location with enough space (a floor, or the side/underside of a solid non-track block; see [3D spatial railways](#3d-spatial-railways) for walls and ceilings).
2. Turn horizontally and watch the angle HUD. Automatic selection chooses the nearest stock or added direction.
3. Right-click when the desired added angle is shown to place a short node. Cardinal and 45° candidates still use Create's normal placement rules.
4. Placing a node does not select it automatically. Right-click it again to choose a connection start.

Before a start is selected, there is no extra ghost model or additional green line preview. This is intentional; the HUD tells you the angle. An obstructed or invalid placement target may have no usable HUD or placement result.

## Extending straights and connecting curves

### Same-angle straights

Right-click a single-line node, aim farther away and keep the same candidate axis. Confirm when the connection preview is valid.

For a 1:2 line with ΔX:ΔZ = +2:+1, neighboring centers advance two blocks along X and one along Z. A longer straight creates nodes at each such step. Reverse extension works too; the direction signs follow the actual extension direction.

The target snaps to an integer step. A target too close to the start may snap back to the same node: a zero-length connection is invalid, so aim farther away. Split very long builds into several connections when they exceed Create's single-connection limit.

### Turns and stock-track connections

After choosing a start, select another angle for an empty target, or point at an existing track. An existing target retains its real axis; Alt does not force it into a different direction.

Create's length, slope and turning-space restrictions still apply. The default placement can leave straight approaches before the turn. Hold the sprint key, left Ctrl by default, to devote more space to a smoother curve. This does not bypass insufficient-space restrictions.

Longer integer steps mean coarser changes to where a turn begins. Move the target or build a straight approach first if necessary. Overlapping slopes within one block are not supported; for cross-plane climbs, helices and multi-span smoothing, see [3D spatial railways](#3d-spatial-railways).

![Actual green curved preview with a locked angle and Create's normal connection prompt](../images/showcase/04-preview-en.png)

## Angles and controls

| Ratio family | Smaller horizontal angle | Example center-to-center step |
| --- | ---: | --- |
| 1:2 | 26.565° | ΔX:ΔZ = +2:+1 |
| 1:3 | 18.435° | ΔX:ΔZ = +3:+1 |
| 3:4 | 36.870° | ΔX:ΔZ = +4:+3 |
| 1:6 | 9.462° | ΔX:ΔZ = +6:+1 |

Each family has rotated and mirrored variants. With stock cardinal and diagonal directions, there are 20 undirected axes. The family name describes the ratio; a 1:2 HUD can therefore show +1:+2 or -2:+1 as well as +2:+1.

Angles range from 0° up to, but not including, 180°. They describe an undirected axis: reversing a straight may leave the angle unchanged while reversing the signs of the direction ratio. Floors display **Horizontal angle**; walls and ceilings display their attached surface (such as **North wall angle** or **Ceiling angle**). Sloped tracks show their in-plane projection, not a gradient reading.

| Action | Control |
| --- | --- |
| Automatic angle | Turn your view; nearest candidate wins, with stock directions preferred on exact boundaries |
| Lock an angle | Hold left Alt with a valid track target |
| Cycle angles | Keep Alt held and scroll; this consumes scrolling instead of changing the hotbar |
| Return to automatic | Release Alt |
| Smoother curve | Hold the sprint key during the connection preview; left Ctrl by default |
| Clear a selected start | Use Create's sneak-right-click clearing behavior |

Rebind Alt under the Create: Rails Extended control category. The curve modifier is your sprint binding, which need not remain the physical Ctrl key.

While locked, you can move your view and target and place repeatedly. Briefly losing the target hides the HUD but may preserve the lock. Opening a screen, losing window focus, changing the effective hand or item, or leaving the world clears it; release and press the key again to reactivate.

While the HUD says Syncing, local previews remain possible, but clicks do not place anything and are not queued. Wait for confirmation, then click again. Locking only controls empty-target candidates, not existing track axes.

![Actual English HUD showing 26.565 degrees, +2:+1 and Locked](../images/showcase/04-hud-en.png)

*The first line shows horizontal angle; the second shows exact direction and Auto / Locked / Syncing. If the angle turns red, also read Create's normal failure message.*

The HUD hides with hidden GUI, open screens, spectator mode, no held track or no valid target. It covers standalone placement, existing-track selection and connections. Main hand takes priority; the mod does not expand Create's offhand rules.

## Survival material costs

**Each new short node costs one track item. Each new straight connection between adjacent nodes has an additional cost.**

| Ratio | One new node | One new straight link | Extend an existing node by one unit: node + link |
| --- | ---: | ---: | ---: |
| 1:2 | 1 | 1 | 2 |
| 1:3 | 1 | 2 | 3 |
| 3:4 | 1 | 4 | 5 |
| 1:6 | 1 | 5 | 6 |

Examples:

- Build a fresh 1:2 A—B: two nodes plus one link cost 3 tracks.
- Build a fresh 1:2 A—B—C: three nodes plus two links cost 5 tracks.
- If A and B already exist, adding their missing 3:4 link costs 4 tracks, with no additional node charge.
- An isolated 1:6 short node still costs only 1 track. Pay for the long gap when you actually connect it.

Existing same-axis nodes and links are not charged again, and their saved materials are preserved. Failed, blocked or canceled placement should not charge for work that did not happen. Creative mode consumes no materials. Stock track, curves and paving retain Create's costs.

In survival, removing a node returns its material and separately refunds removed straight links; curves follow Create's own refunds. Removing a multi-axis node removes the whole block's lines and associated connections, not just one chosen axis.

## Crossings, branches and signals

Different in-plane lines (on floors, walls or ceilings) may cross or share a block. An undirected axis can only occur once in the same node. A crossing can also lie between two nodes; not every intersection is a selectable node.

**Crossing does not create a route change.** Build an actual connecting curve to move between lines. You can attach a curved branch to a straight, but cannot start a connection directly from a multi-axis crossing block.

Bind signals, observers and scheduled station stops to single-line, unsmoothed straight segments (including on walls and ceilings)—not multi-axis crossings or center-smoothed interior nodes. A node already holding a bound facility must have that binding removed before it is converted to a multi-axis crossing; place the facility appropriately afterward. **Train assembly and disassembly are restricted to flat, unsmoothed, single-line cardinal (X/Z) ground tracks**, and disassembly is blocked while any carriage occupies a spatial track segment.

In-plane crossings and 3D carriage-envelope conflicts integrate with Create signal sections. Place sensible signals around conflict areas and check the layout with test trains. Unsignaled crossings are not automatically collision-proof. Complete railway operations and all chained-signal arrangements have not been exhaustively validated.

## Materials, paving and Steam 'n' Rails

New track takes the corresponding held item's material. Reused track keeps its existing material. Offhand paving and metal girders follow Create's normal rules, and spatial 3D curves support offhand **Metal Girders** following the true 3D helical roll. The mod does not automatically create a usable gauge transition between incompatible track types.

With the Steam 'n' Rails 1.21.1 community port 0.2.1, standard, wide, narrow, monorail and standard/wide/narrow phantom track models, selection and previews have been checked across added ground angles, spatial planes and twisted 3D curves, including prevention of the 1-tick Andesite flash on right-click placement. Twist-adaptive sub-segmentation keeps monorail I-beam flanges and dual rails continuous on twisted spans. Unlisted universal materials, track casings, decorative slabs and other versions are not guaranteed compatible.

Monorail's green preview lines may be wider than the beam model. This add-on follows upstream preview behavior instead of adding a separate correction. Phantom track has visibility rules; a hidden model is not necessarily missing track. Check held items and the upstream visibility conditions first.

See [actual standard, wide, narrow and monorail transitions](gallery.md#optional-steam-n-rails-styles). These pictures do not certify every version, style or train-operation scenario.

## Long-track and site limitations

- The middle of a long step is not an arbitrary split or connection point. Aim near the owning node's center.
- Server reach and obstruction checks are not bypassed. Move closer to the node if selection is difficult.
- Solid obstacles prevent placement. Track crossing is not permission to build through arbitrary blocks; slope overlaps and automatic grade separation are not supported.
- Empty blocks between nodes have no persistent placeholder protection. Other blocks can still be placed into a track later.
- An isolated node can remain in the world and be extended, but connect it into an actual route before using stations, signals or trains.

<a id="3d-spatial-railways"></a>

## 3D spatial railways (walls and ceilings, 0.1.15)

### Placing on walls and ceilings

Aim the same ordinary Create (or supported Steam 'n' Rails) track item at a block side or underside to place spatial track nodes (`morerailangle:spatial_track_anchor`). Floors (`UP`), ceilings (`DOWN`) and north/south/east/west walls each support stock cardinal/45° plus `1:2`, `1:3`, `3:4` and `1:6` (all 20 undirected axes), short nodes extending into straight runs, in-plane crossings, Alt/scroll locking, and identical survival track/link costs and refunds.

Wall and ceiling nodes require a **non-track block with a non-empty collision shape** directly behind the attached face; otherwise placement reports **Surface does not support spatial track placement** (`create.track.spatial_unsupported`). On non-floor faces, the HUD identifies the active surface (e.g., **North wall angle**, **Ceiling angle**).

### Cross-plane curves, helices and twists

Start from any single-line node to connect across planes or twist along an axis—building floor-wall-ceiling climbs, inner/outer helices in any supported ratio, and barrel-roll transitions. Curves use double-reflection rotation-minimizing frames (RMF) and curvature-optimized 3D Bezier handles, with offhand **Metal Girder** support. A single span's roll twist cannot exceed **125°**; larger twists prompt you to split the transition (`create.track.spatial_twist_too_steep`).

### Multi-span continuous smoothing and adaptive rendering

Matching Create's slope-smoothing behavior, an unbound, straight-link-free single-line intermediate node sitting between out-of-plane curves, axial twists, 3D curved ground spirals, monorail slopes or crests/valleys automatically collapses to its face center with relaxed tangents and C¹ cubic Hermite roll-rate (`TwistRate`) smoothing. If the next segment continues flat in the same plane, the endpoint remains unsmoothed; breaking either side automatically restores the unsmoothed node while preserving survival track and girder refunds.

Render-only twist-adaptive sub-segmentation (targeting `<= 1.5°` roll step) tracks true 3D helical chords for dual rails, monorail I-beam flanges and girders without altering sleeper spacing or `TrackGraph` physics cost.

### Trains, camera roll and facility rules

Bogeys, carriages, couplings and seated passenger models follow 3D track frames. Seated players receive gimbal-lock-free seat-local camera roll with smooth entry/exit view handoff and rotated 3D raycasting—**allowing direct right-click interaction with Train Controls while seated**—plus collision-safe dismount offsets.

Signals, observers and scheduled station stops remain valid on single-line unsmoothed straight tracks on walls and ceilings, but **train assembly (creating a new train) and disassembly are restricted to flat, unsmoothed, single-line cardinal (X/Z) ground tracks**, and disassembly is blocked while any carriage occupies a spatial track segment.

<a id="copying-schematics"></a>

## Copying schematics

Select and save an area with Create's Schematic and Quill, then deploy with **horizontal or full 3D X/Y/Z rotation** and mirroring using Create's controls. Use creative instant printing or a Schematicannon; no extra tool is needed.

- **Select both endpoint nodes of every connection you want to keep.** Straight links require both endpoints inside the selection. Selecting just one creates a short node, not an extension into the old railway outside the selection.
- Curves and spatial 3D curves involving this mod's nodes also require both complete endpoints. Curves are kept whole, not clipped at the selection boundary; the middle of a curve may extend outside that boundary.
- Spatial nodes, straight links, per-axis materials (including mixed crossings), smoothed 3D curves and twist rates are preserved across 3D rotations and mirrors. Supply the corresponding regular track items, not a technical node item.
- The material table above still applies. A two-way straight link is charged once; identical existing tracks are not charged again. If only one endpoint is new, it pays for the missing link. Curves and girders use Create's costs.
- Refill missing materials and resume through Create's cannon controls. Replacement settings, incompatible targets and world borders can still cause skipped positions. Finishing a print does not guarantee that every requested track was placed.
- Check joints, materials and signal sections before operating trains. Tracks outside the selection and the original world's train-occupancy state are not copied. Multiplayer and full train operations still require scenario-specific validation.

## Jade names and icons (optional)

Single-material nodes, including same-material crossings, display the saved track material's name and item icon. This includes wide, narrow, monorail and phantom tracks. Mixed-material or mixed-style crossings display a fixed **Generic Crossing** title, without switching with the view angle or using one component track's icon for the whole crossing.

The real source mod and registry ID are unchanged. Advanced debugging may still show `morerailangle:rational_track_anchor` (ground added-angle node) or `morerailangle:spatial_track_anchor` (spatial track node); that is expected. Before material data arrives, Jade keeps the default title rather than guessing. Jade is optional; the checked baseline is 15.10.6, including coexistence with Jade Addons 6.0.1.

## Updating and backups

Close the game and back up your world before updating. Remove the old More Rail Angle / morerailangle JAR, then install the new one: they are the same mod and must not coexist.

- **0.1.11.1 → 0.1.12:** no track rebuilding is required; rebranding does not change saved track data.
- **0.1.14 → 0.1.15:** no rebuilding of existing ground tracks is required. Worlds containing newly placed spatial tracks require 0.1.15+.
- **0.1.13 → 0.1.14:** no rebuilding required. Shape queries, destruction particles and English metadata are corrected without save changes.
- **0.1.12 → 0.1.13:** no rebuilding required. Re-export old schematics: material or connection data missing from an old blueprint cannot be recovered automatically.
- **0.1.10.4 → 0.1.11 / 0.1.12:** existing geometry and data are retained, with updated model layout. Back up first.
- **0.1.9 and earlier:** no old-track migration is provided. Back up and remove added tracks in the old version before updating and rebuilding. Do not overwrite the original world as your test.

This release does not add migration support for older versions. If you do not know a world's version history, keep the original and test a copy.

## Getting help

See the [FAQ](faq.md) for junction restrictions, invalid targets, selection difficulty, wide previews and text problems. Include versions, operation order and screenshots in reports. Do not publish account tokens or unchecked full client logs.
