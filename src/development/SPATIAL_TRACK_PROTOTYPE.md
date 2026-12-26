# Spatial railway verification (P0 + P1 + P2 + P3 + P4)

The production spatial railway implementation lives in `src/main` under
`com.damoc.morerailangle.track.spatial` and `morerailangle:spatial_track_anchor`, reusing
Create's stock track items, `TrackShape` models, `RationalTrackModel`, `BezierConnection`,
`TrackGraph`, Flywheel instancing, schematic pipeline, and station/signal targeting APIs.
Ground-only tracks and ground trains bypass all spatial hooks with zero runtime overhead.

## Implemented milestones

1. **P0 — Reversal-symmetric RMF normals, local-normal alignment & dynamic 3D pose**:
   - `SpatialCurves`: canonical-endpoint Wang et al. double reflection RMF propagation plus
     arc-length smoothstep twist (`< 1e-6°` reversal symmetry), local-normal `3/16` segment shift.
   - `SpatialSegmentAnglesMixin` & `SpatialFakeTrackMixin`: quaternion tie/rail poses without
     gimbal lock and bypass of XZ-projected `FakeTrackBlock` rasterization.
   - `SpatialPose`: lazy entity-local activation only when a wheel touches a spatial edge,
     single-bogey and `>90°` twist support, contact collision, and world-reload reconstruction.
2. **P1 — Placement, 3D intersections & facilities**:
   - Wall/ceiling `TrackBlockItem` placement, cross-plane 3D Bezier curves, 3D preview lines,
     3D carriage-envelope `SpatialIntersections`, signal/station targeting, and assembly guards on
     non-`UP` tracks.
3. **P2a — Seated passenger 3D pose, rendering, camera roll & safe dismount**:
   - `SpatialPassengerMixin`: torso-centered seat transform fixing stock Create's `-2 * ySize`
     inversion drop on walls/ceilings (bit-identical to stock at `R = I`), plus collision-free
     dismount nudging.
   - `SpatialCameraMath` + `SpatialPassengerCamera` + `SpatialCameraMixin` +
     `SpatialPassengerRotationMixin`: gimbal-lock-free `qWorld = frame * qLocal` YXZ Euler camera
     roll, seat-local mouse look with smooth entry/exit world-look handoff, and rotated 3D eye
     position before detached third-person zoom.
   - `SpatialEntityRenderMixin`: rotates seated passenger models around their torso center.
4. **P2b — Full 3D schematics & structure transforms**:
   - `CarrierTrackNode` shared across `RationalTrackBlockEntity` and `SpatialTrackBlockEntity`
     for unified `TrackSchematicData` export sanitization, requirements, `IMergeableBE` merging,
     `SchematicPrinterMixin`, and `SchematicannonMaterialMixin`.
   - `ShortCurveRestoreMixin` & `ShortCurveTransformMixin`: preserves exact physical/spatial curve
     ports without `TrackNodeLocation` Y-truncation and transforms spatial curves across full 3D
     X/Y/Z `StructureTransform` rotations and mirrors.
5. **P3 — All 20 in-plane axes on walls & ceilings**:
   - `SpatialTrackBlock` (`RATIONAL_LANE`) + `SpatialTrackBlockEntity` (`TrackLane` +
     `straightLinks` + backward-compatible legacy `SpatialLanes` NBT decoding) +
     `SpatialStraightLinks` + `SpatialPlane` 20-axis rational geometry and exact 3D clearance.
   - `AngleLockState` (`SPATIAL_AXIS_COUNT = 20`) + `PreciseAngleControl` +
     `RationalTrackPreviewOverlay` + `RationalTrackTargeting` + `SpatialTrackPlacement`
     (survival `axis.cost()` pricing, break/wrench refunds, multi-lane crossings, and 3D Bezier
     transitions).
   - `CenteredCurve` 3D collar generalization, `LaneLocation` 3D `yOffsetPixels` tagging,
     `TrackLanePropagationMixin`, `RationalTrackGraphLookup`, `CenteredCurveLocationMixin`,
     `TrackGraphWalkMixin`, `SpatialTrackRenderer` (`RationalTrackModel.renderSpatialRange`),
     `RationalTrackPicking`, and `TrackBlockOutlineMixin`.
6. **P4 — General 3D curvature-optimal handles, `SO(3)` placement, girders & curve picking**:
   - `SpatialCurveHandles` + `SpatialCurves`: canonical-endpoint bit-identical handle solver
     with exact coplanar circular arcs, exact perpendicular 180° U-loops, and an allocation-free
     curvature-maximizing search for arbitrary skew/helical/parallel-tangent 3D S-bends (including
     `0°` helices). `RationalCurveHandlesMixin` intercepts at `@At("HEAD")` so parallel-XZ
     early-return branches cannot bypass the 3D handle solver.
   - `SpatialTrackPlacement` + `RationalTrackGraphLookup`: general 4-orientation `(σ1, σ2)`
     `SO(3)` tangent selection across skew/outer-wrap/overhang transitions, 6-face
     `SpatialTrackBlock` support (including `NORMAL == Direction.UP` after `Axis.X`/`Axis.Z`
     `StructureTransform`s), and `TrackInventory.countItem`/`consumeItem` fix so survival-mode
     `METAL_GIRDER` checks/consumption work on spatial curves.
   - `RationalTrackTargeting` + `AngleLockState` + `PreciseAngleControl` +
     `TrackPlacementClientMixin`: bidirectional `Wall/Ceiling <-> Ground Rational` targeting,
     unified 20-angle locking across all 6 faces, and null-plan guard for spatial-to-ground
     rational previews.
   - `SpatialGirderAnglesMixin` + `SpatialSegmentAnglesMixin` + `TrackBlockOutlineMixin`:
     midpoint-normal quaternion segment and 3D girder baking (Flywheel + fallback), plus exact
     quaternion 3D curve ray-picking and selection outlines.
   - Verified with 62/62 JUnit tests (`SpatialHelixAndHandlesTest`), 69/69 server GameTests
     (`SpatialHelixGameTests`: interactive `2:1` inner helix with 2-carriage train + seated
     passenger, interactive `4:3` outer girder-supported helix with 2-carriage train, `0°`
     parallel-axis helix, outer overhang U-wrap, and `SpatialTrackBlock(NORMAL=UP)` graph merge),
     and live WSLg client runs (`flywheel:indirect`, `flywheel:off`, negative control, and
     `blueprintCheck`). (The `flywheel:indirect` entry curve gap on `spatial-helix-outer-girder.png`
     is resolved in section 7 below.)
7. **Deep Audit & Regression Hardening**:
   - **Schematics, 3D transforms & `TrackGraph` topology**:
     - `ShortCurveRestoreMixin`: `@At("HEAD")` early return for spatial curves so Create's
       `TrackBlockEntityTilt.restoreToOriginalCurve` does not flatten vertical tangents onto XZ
       during `writeSafe` or `transform`.
     - `SpatialPlane`, `ShortCurveTransformMixin`, `SpatialTrackBlock`, `SpatialTrackBlockEntity`,
       and `RationalTrackBlockEntity`: exact integer-basis 90°-step `applyExactUncentered` and
       `1/16`-grid coordinate snapping (`snapCoord`/`snapNearGrid`/`yOffsetPixels`) across all
       mixed/3D curve endpoints.
     - `RationalTrackBlock` & `SpatialTrackBlock`: removed `if (linear)` guard when emitting
       stock-lane half-block outer ports during `getConnected(..., false, null)` so breaking a
       multi-lane crossing containing a stock lane cleanly splits graphs with zero 0-edge orphans.
     - `SpatialTrackBlockEntity`: calls `TrackPropagator.onRailRemoved` before mutating lanes on
       `usesCenteredGraph()` `false -> true` transitions or `replaceLanes`, plus
       `validateConnections()` in `accept()` (and `restoredTrackData`/`knownTrackMaterials` flags on
       `RationalTrackBlockEntity` + `getCloneItemStack`).
     - `TrackSchematicData`: class-based dispatch (`instanceof RationalTrackBlockEntity` vs
       `SpatialTrackBlockEntity`) instead of `face == Direction.UP`, `existing.getClass() ==
       incoming.getClass()` compatibility/link ownership checks, and `spatialBound` check on
       non-`UP` faces.
     - `SchematicPrinterMixin`: skips `shouldPlaceBlock` recursion on already-placed matching
       stock `TrackBlockEntity` peers when `replaceBlockEntities == false`.
     - `LaneLocation`: populates `yOffsetPixels` for uncentered spatial curve endpoints so
       `TrackGraphHelper.getBezierGraphLocationAt` resolves horizontal wall curves.
     - `TrackGraphWalkMixin`: checks `{-1, 0}^3` neighbor cells and carrier-plane distance
       `< 1e-3`.
     - Localization: added `message.morerailangle.face.up` in `en_us.json` and `zh_cn.json`.
   - **Train assembly orientation, `SpatialPose` resilience & camera/passenger raycasting**:
     - `SpatialFrame` & `SpatialPose`: applies `Mth.wrapDegrees(initialYaw + 180.0f)` so trains
       assembled facing `NORTH`/`SOUTH`/`WEST`/`EAST` all align identically (accounting for Create's
       backward-pointing `assemblyDirection`). Replaced separate pose fields with an atomic
       `volatile State(previous, current)` snapshot, prevented off-thread bounding-box mutation in
       `tryLazyInit`, guarded derailment/interdimensional/dimension mismatch states with `clear()`,
       and added resilient `upHint` fallback plus teleport/orientation-change interpolation resets.
     - `SpatialBogeyRenderMixin` & `SpatialCouplingMixin`: dimension-matched entity lookup and
       `bogey.isUpsideDown()` support.
     - `SpatialTrainDisassemblyMixin`: blocks `Train.canDisassemble()` while any carriage occupies
       a spatial edge or active `SpatialPose`.
     - `SpatialCameraMath`: analytical `|sinX| >= 1 - 1e-6` branch preventing `±90°` vertical
       pitch gimbal-lock snaps.
     - `SpatialPassengerCamera`, `SpatialCameraMixin`, `SpatialEntityRenderMixin`,
       `SpatialPlayerViewMixin`, & `SpatialLocalPlayerPacketMixin`: smooth `partialTick` origin
       interpolation, immediate dismount/deactivation handoff in `computeCameraAngles`,
       `WeakReference<LocalPlayer>` respawn safety, normal-tilt-only rotation for non-player
       passengers (preserving world yaw), rotated 3D eye/view vector raycasting, and world-angle
       `sendPosition` packet wrapping.
   - **Track overlays & showcase**:
     - `SpatialTrackOverlayClient`, `RationalTrackBlock`, & `SpatialTrackOverlayMixin`: removed
       extra `+0.25f` floating overlay offset, handled single-stock-lane rational overlays, and
       enabled rolled 3D overlays on spatial curves anchored to ordinary ground `TrackBlock`s.
     - `SpatialHelixRoutes`: placed `primary = true` on `axisPos` in `connectGroundToAxis` so
       `spatial-helix-outer-girder.png` renders its horizontal ground entry curve continuously in
       both `flywheel:indirect` and `flywheel:off`.
   - Verified with 65/65 JUnit tests (`SpatialCameraMathTest`, `SpatialFrameTest`,
     `SpatialRationalPlaneTest`), 74/74 server GameTests (`SpatialAuditRegressionGameTests`),
     negative control (`exit 1`), `flywheel:indirect` (visually confirmed continuous entry curve in
     `spatial-helix-outer-girder.png`), and `flywheel:off`.
8. **Continuous 3D Chain Smoothing (`SpatialTrackSmoothing`)**:
   - Generalizes Create's `TrackBlockEntityTilt` semantics to 3D helices and multi-segment
     rational/spatial slopes while keeping pure vanilla 2D ground stock slopes untouched.
   - Out-of-plane continuation rule: an unbound, single-lane, straight-link-free intermediate
     anchor `B` collapses to its face center `M_B` only when both reciprocal peers lie out-of-plane
     relative to `B`; if either peer shares `B`'s normal and plane elevation (flat continuation),
     `B` stays unsmoothed and the incoming curve remains unchanged.
   - Canonical Jacobi `G^2` cubic Bezier tangent relaxation (`16` sweeps, `RELAX_SWEEPS = 16`,
     chord-dot guard `> 0.1`, min radius `>= 2.0`) computes shared 3D tangents and orthogonal face
     normals across open chains (up to 32 interior nodes per side) and closed loops, with
     reversal/cyclic-shift bit symmetry.
   - `ShortCurveRestoreMixin`, `ShortCurveTransformMixin`, `SpatialBezierMixin`,
     `SpatialTrackBlockConnectedMixin`, `SpatialTrackModelMixin`, `CenteredCurveLocationMixin`,
     `SpatialTrackBlock`, `RationalTrackBlock`, `SpatialTrackRenderer`, `RationalTrackRenderer`,
     `TrackOverlay`, and `SpatialTrackPlacement`: persist `"SpatialSmoothed"` and `"SmoothSigns"`
     (original exit unit vectors transformed cleanly across X/Y/Z/mirror), preserve survival
     `"PaidCost"` for track and `2x` girder drops (resetting to `-1` once both ends un-smooth),
     expose an untagged center `TrackNode` at `M_B` using the smoothed curve's orthogonal normal
     (emitting the forced node even on `linear == true` initial seeding when `connectedTo == null`),
     hide flat anchor models while smoothed, block overlays on tilted anchors, and automatically
     un-smooth (`undoSmoothing`) on `tick()` when a side is broken or invalidated (re-relaxing
     surviving smoothed peers).
   - Verified with 69/69 JUnit tests (`SpatialTrackSmoothingTest`), 75/75 server GameTests
     (`SpatialHelixGameTests` and
     `SpatialAuditRegressionGameTests.slopeFollowedByFlatStaysUnchangedWhileContinuedSlopeSmoothsAndUndoes`;
     also isolated `mra24` mid-air drops from `mra12`'s item count box in `RationalTrackGameTests`),
     `flywheel:indirect` (`SpatialTrackCheck` now asserts client `SpatialSmoothed` sync at `p0..p4`,
     plus visual inspection of continuous spirals and girders in `spatial-helix-inner.png` and
     `spatial-helix-outer-girder.png`), `flywheel:off`, and `blueprintCheck`.
9. **Optional Steam 'n' Rails `0.2.1` spatial compatibility & placement flash guard**:
   - Added full optional support for wide, narrow, monorail, and phantom track styles across
     spatial planes and twisted curves (`TrackStyle`, `TrackModelParts`,
     `SpatialGirderAnglesMixin`, `SpatialModelBlockRendererMixin`,
     `SpatialCurvedInteractionMixin`, `TrackBlockOutlineMixin`, `SpatialBogeyRenderMixin`, and
     `SpatialBezierMixin`), while using non-blocking chunk checks in `SpatialTrackTargetingMixin`
     to prevent `"Saving worlds"` hangs on unloaded station chunks.
   - Guarded `RationalTrackRenderer`, `SpatialTrackRenderer`, and `TrackBlockOutlineMixin` with
     `anchor.hasRestoredTrackData()` on `ClientLevel` so right-clicking a Steam 'n' Rails track
     no longer flashes an Andesite track during the 1-tick block-update gap.
10. **Twist-adaptive rendering & $C^1$ Hermite multi-span twist-rate smoothing**:
    - `SpatialCurveRenderer` (wired through `SpatialTrackRendererMixin` and
      `SpatialTrackVisualMixin`) performs render-only twist-adaptive sub-segmentation targeting
      `<= 1.5°` roll steps, tracking true 3D helical chords for dual rails, monorail I-beam
      flanges, and girders without changing sleeper midpoints or `TrackGraph` physics cost.
    - `SpatialCurves` (`TwistRateHolder`) and `SpatialTrackSmoothing` persist Fritsch-Carlson
      monotone cubic Hermite roll velocities (`"TwistRate1"` / `"TwistRate2"`) across NBT,
      `secondary()`, `clone()`, and mirrored `StructureTransform`s, and extend 3D smoothing to
      curved ground spirals, monorail slopes, crests/valleys, and mixed chains.
    - Verified with 77/77 JUnit tests (`SpatialCurveRendererTest`) and 80/80 NeoForge GameTests
      (`SpatialAuditRegressionGameTests.continuousTwistAndAll3dConnectionTypesSmoothCleanly`).

## Reproduce

```sh
./gradlew spotlessApply && ./gradlew test check build
rm -rf /tmp/mra-spatial-p4-gt && ./gradlew runGameTestServer -PgameTestDirectory=/tmp/mra-spatial-p4-gt
./gradlew runClient -PspatialTrackCheck -PclientCheckForceFailure
./gradlew runClient -PspatialTrackCheck
./gradlew runClient -PspatialTrackCheck -PspatialBackend=flywheel:off
./gradlew runClient -PblueprintCheck
```
