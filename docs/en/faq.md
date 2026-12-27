# Frequently asked questions

[Home](../../README.en.md) · [Player guide](guide.md) · [Gallery](gallery.md) · [简体中文](../zh-CN/faq.md)

## Installation and updates

### Is it standalone? Does it support Fabric or older Minecraft versions?

No: Create is required. This release targets Minecraft 1.21.1 / NeoForge. No Fabric, Forge or other Minecraft-version package is provided. Do not mix loaders simply because the files are all JARs.

### Why is the loader reporting a duplicate mod?

Create: Rails Extended and the previous More Rail Angle are the same mod with different branding and filenames. Remove the old morerailangle JAR and keep only the new version. Multiplayer clients and servers also need matching versions.

### Why does the ZIP from GitHub not work in the mods folder?

The Source code ZIP is not an installable mod. Expand the release's Assets and download create-rails-extended-0.1.15.jar. SHA256SUMS.txt is a download checksum file, not a mod.

### Must I rebuild tracks after updating?

No rebuilding of existing ground tracks is required from 0.1.11.1 to 0.1.12, 0.1.12 to 0.1.13, 0.1.13 to 0.1.14, or 0.1.14 to 0.1.15; re-export old schematics, and open worlds containing spatial tracks with 0.1.15+. Versions 0.1.9 and earlier have no old-track migration: back up and remove added tracks in the old version, then update and rebuild. See [updating and backups](guide.md#updating-and-backups).

## Placement and angles

### No ghost model appears. Is the mod installed incorrectly?

Before selecting a start, no additional ghost model or green lines are drawn. This is intentional. Hold track and aim at a valid location to see the angle HUD; selecting a start enables the connection preview.

### Why does 1:2 show +2:+1? Why does reversing keep the same angle?

1:2 names a ratio family. The HUD shows the actual ΔX:ΔZ direction. Angles describe undirected axes from 0° to below 180°; signs distinguish travel directions, so +2:+1 and -2:-1 can have the same horizontal angle.

### How do I choose one exact angle?

Hold left Alt with a valid target, then scroll. You can move your view and target while locked. Release Alt for automatic selection. Rebind Precise track angle if another mod conflicts with the key. Stock cardinal and 45° axes are included too.

### Alt does nothing, or stops locking after opening a menu.

Make sure the game window has focus, no screen is open, and you are holding track with a valid target. Losing focus, switching hands/items or opening a screen clears the lock: release the key before pressing it again. The gallery shows a real acknowledged lock, but automated capture does not replace physical Alt/scroll testing; complete input scenarios remain unverified. Report a failure if the normal conditions are met.

### Clicking during Syncing does nothing. Was the click lost?

Placement is intentionally blocked until the angle is confirmed, to prevent placing at a stale angle. Clicks are not queued. Wait for confirmation and click again. If Syncing persists, check the connection and matching client/server versions.

### Why can't I extend a straight at the same angle?

Select a single-line node, keep the same target axis and height, and aim at least one neighboring-node step away. A very close target can snap back onto the start and become invalid. The middle of a long model is not necessarily a node. Read the HUD and Create's failure message instead of relying on the model's visible end alone.

### Why can't I assemble trains on spatial, angled or curved tracks?

Scheduled station stops remain valid on single-line unsmoothed straight tracks (including on walls and ceilings). Matching stock Create rules, however, **train assembly and disassembly are restricted to flat, unsmoothed, single-line cardinal (X/Z) ground tracks**—not spatial, angled, curved or center-smoothed tracks. Trains also cannot be disassembled while any carriage occupies a spatial track segment.

### What does "Surface does not support spatial track placement" mean?

Wall and ceiling nodes require a non-track block with a non-empty collision shape directly behind the attached face (they cannot float in air or attach to the back of another track). Place a solid supporting block behind that face first.

### Why did interior nodes in a helix or twist automatically collapse into a smooth curve?

Matching Create's slope-smoothing rules, an unbound, straight-link-free single-line intermediate node sitting between out-of-plane curves, twists, 3D spirals or crests/valleys automatically collapses to its face center with relaxed tangents and C¹ Hermite twist-rate smoothing. Flat continuations in the same plane leave the endpoint unsmoothed, and breaking either side automatically restores the unsmoothed node.

### What should I do when prompted that the twist angle is too large for a single span?

The roll twist across a single spatial span exceeds the safe limit (**125°**). Insert an intermediate node to split the transition; consecutive twisted spans automatically receive C¹ Hermite twist-rate smoothing and twist-adaptive sub-segmented rendering.

### Can I operate Train Controls while seated on a spatial train?

Yes. Seated players receive gimbal-lock-free seat-local camera roll, smooth entry/exit view handoff and rotated 3D raycasting, so you can right-click **Train Controls** directly while seated on wall, ceiling or tilted tracks. Dismounting automatically searches for a collision-safe offset.

### Should I bypass the warning that a connection cannot start from a junction?

No. This keeps Create's rule: even if you can distinguish a specific line, a multi-axis junction cannot be a connection start. Start at a single-line segment before or after it. Signals and stations belong on single-line segments too.

### Can I build switches? Does crossing automatically connect routes?

You can build branches using actual connecting curves. Merely crossing tracks does not let trains change routes. Each line remains its own path unless you build a real connection.

### Holding Ctrl still does not allow a curve.

Ctrl is the default sprint binding and requests a smoother curve. It does not remove Create's space, length or slope restrictions. Move the endpoints apart, change the target direction or build in several stages. If sprint is rebound, use that key instead.

### How do I connect at the exact middle of a long track step?

Arbitrary connection points inside a primitive are not supported. Select near its owning node's center or change the layout. The add-on does not expand server reach or ignore obstructions to force selection.

## Materials, appearance and compatibility

### Why does Jade's track name differ from the debug ID?

Jade displays the saved track material's name and icon on both ground (`morerailangle:rational_track_anchor`) and spatial (`morerailangle:spatial_track_anchor`) nodes; mixed-material crossings show Generic Crossing. The underlying block still belongs to this add-on, so its registry ID and source are not disguised as Create or Steam 'n' Rails. Before material data arrives from the server, its technical node name may appear briefly.

### Why does a copied schematic not connect to nodes outside the selection?

Both endpoints of straight links and curves involving added nodes must be selected. Tracks outside the selection are not copied or connected automatically. Expand the selection and export again. Re-export older schematics to restore material or connection information missing from their saved data. See the [schematic guide](guide.md#copying-schematics).

### Why does an isolated 1:6 node cost only one item instead of six?

An isolated node is now one block long. The straight link to its neighbor costs another five items. Starting from an existing node, creating and connecting the next node therefore costs six total. See the [material table](guide.md#survival-material-costs).

### Why did breaking a crossing remove the other directions too?

Multi-axis tracks in one block are removed together, including their associated connections and corresponding refunds. There is no separate mode to remove only one axis from that block.

### The green monorail curve preview is wider than the beam. Is that normal?

The preview uses the width supplied by Create / Steam 'n' Rails, without an extra override based on the physical beam. Its lines need not match the beam edges. This difference alone does not indicate an incorrect model gauge.

### Can wide and narrow tracks automatically transition into each other?

No. Rendering different styles does not supply automatic gauge conversion or make every bogey compatible. Use matching track types and suitable bogeys under the upstream mod's rules.

### Is Steam 'n' Rails required? Are all versions supported?

It is optional. Checks target the 1.21.1 community port version 0.2.1 on NeoForge 21.1.234. Other versions, unlisted materials, track casings and decorative slabs are not automatically considered supported.

### A phantom track is invisible. Has it been deleted?

Check upstream held-item and visibility conditions first. Hiding the model is part of that track style and does not necessarily mean the track or route data is missing. Report it with screenshots if it remains wrong under the expected conditions.

## Known issues and reporting

### Does adding signals guarantee that a crossing can never collide?

Protection depends on section boundaries, signal placement, routes and train operation—not simply on the presence of a signal. Unsignaled crossings are not automatically collision-proof. Complete scheduled driving, bidirectional chained signaling and all multiplayer scenarios have not been comprehensively validated. Test your routes with trains in a backed-up world.

### Text becomes blank or incorrect after a resource reload.

Intermittent font-reload issues occurred previously. They did not recur in this round, but the cause is not declared fixed. Save and restart the client, then check resource packs and versions. You do not need to delete the world or rebuild track for this issue. Record whether you changed language or reloaded resources before it happened.

### How do I make a useful report?

Open an [issue](https://github.com/damocjwj/create-rails-extended/issues) and include:

1. Minecraft, NeoForge, Create, this add-on and Steam 'n' Rails versions.
2. Singleplayer or multiplayer, plus relevant rendering and railway add-ons.
3. Steps from an empty area, construction order, endpoint angles or coordinates.
4. Expected versus actual behavior, with screenshots or a short video.
5. For delays, whether the pause occurs before the green preview or after confirming placement, and whether camera movement remains responsive.

Share relevant log excerpts only after removing account tokens, private server addresses and personal paths. Reports about unverified scenarios are welcome; a full-release label does not mean every scenario has passed testing.
