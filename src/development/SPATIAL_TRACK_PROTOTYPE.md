# Spatial railway prototype (development only)

This is an **incomplete experimental acceptance fixture**, not a feature of release 0.1.14.
Do not install the release JAR expecting wall tracks. There is no placement item, passenger
support, camera roll, spatial signal protection, schematic support or dimension transfer.

## Reproduce

Java 21 and the project's normal local Create 6.0.10 dependency are required.

```sh
./gradlew runClient -PspatialTrackCheck
./gradlew runClient -PspatialTrackCheck -PspatialBackend=flywheel:off
./gradlew runClient -PspatialTrackCheck -PclientCheckForceFailure
./gradlew test check build
```

The first two commands create separate **new** flat worlds inside
`build/spatial-track-client`; they do not open the player's existing saves. They assemble real
Create trains using a ground station, glued blocks and standard bogeys. The driver only changes
`Train.speed`/`targetSpeed`. It never invokes an extra train tick or teleports a carriage.
Six platform photographs are written under that directory's `screenshots/` folder.
The photo names alone are not proof of success: inspect the numerical `SPATIAL PHOTO` records.

Each run has a UUID and writes `build/validation/client-spatialTrackCheck.txt`.
A normal game shutdown is not success. The current full check deliberately returns **FAIL**
after collecting independent movement evidence because the geometry acceptance gate below
fails and reload/contact acceptance is not implemented. Gradle must exit nonzero.
The forced-failure command must fail before constructing a world.

For server tests, use a new directory (the path below is only an example):

```sh
./gradlew runGameTestServer -PgameTestDirectory=/tmp/mra-regression-new
./gradlew runGameTestServer -PspatialTrackCheck -PgameTestDirectory=/tmp/mra-spatial-new
```

The first command is the existing regression suite. The second also registers two experimental
tests. Its roll geometry test currently fails; do not remove the assertion to obtain a green run.

## Current routes and implementation

- Climb: ordinary assembly runway at Y=80, radius-16 quarter arc, vertical rail,
  second radius-16 arc, inverted runway at Y=128. One double-bogey carriage.
- Roll: separate runway at Z=160, four 32-block straight twist connections, each with a
  90-degree change of normal. Two double-bogey carriages.
- Native `TrackBlockEntity`, `BezierConnection`, `TrackPropagator`, station assembly,
  wheel travel, train ticking, curve renderer and carriage renderers are retained.
- Nodes store normal/tangent block properties and a fixture-only center offset. This keeps
  every port representable in the upstream graph and allows a straight centerline during roll.
  These fields exist only on the development block, not on production tracks.
- `SpatialFrame` is the common double-precision frame and quaternion interpolation utility.
  Body/bogey samples come from native wheel positions and edge normals. No pose packets are added.
- The test train name prefix persists through Create's normal train serialization and scopes
  the experiment; the launch property must also be enabled. Ordinary trains bypass the hooks.
- Both native rendering paths use the same body/bogey transforms. The collider receives the
  inverse matrix; entity bounds transform all eight local-box corners. Passing inverse-matrix
  checks is **not** equivalent to passing physical contact tests.

## Precise development hooks

All injection sites have `require=1` and `allow=1`. Accessor methods target exact fields.

| Hook | Reason and scope |
| --- | --- |
| `SpatialCurveHandlesMixin` | The two exact fixture quarter circles, including reverse endpoint order; analytic `4/3*tan(pi/8)*16`. Other curves untouched. |
| `SpatialAlignmentMixin` | Rebuild pose immediately after native carriage positioning. A TAIL hook is incorrect: subsequent client updates take an earlier return. |
| `SpatialPoseStorageMixin` | Entity-local interpolation, lazy allocation, wheel-data timeout. Reconstructed, not serialized. |
| `SpatialRotationMixin` | Test-carriage local/world transforms, pivot offset and collision rotation state. |
| `SpatialMatrixAccessor` | Populate Create's world-to-local collision matrix from the same quaternion. |
| `SpatialBodyRenderMixin` | Native `applyLocalTransforms`, shared by Flywheel and fallback rendering. |
| `SpatialBogeyRenderMixin` | Native shared bogey transform, with the standard model's local -Z convention. |
| `SpatialCouplingMixin` | Standard bogey connector offsets transformed by the same sampled frame. |

All hooks, blocks, assets and fixtures belong to `sourceSets.development`. They are absent
from the production JAR. `verifyReleaseContents` checks development class exclusion.

## Blocking evidence / incomplete acceptance

1. **Upstream normal evaluation is not reversal-symmetric for twisting track.** On the first
   32-block roll connection, `primary.getNormal(t)` versus `secondary.getNormal(1-t)` differs
   by up to **3.606354 degrees** (257 samples). Endpoint normal data and positions agree.
   The installed Catnip `VecHelper.slerp` bytecode weights its first vector with
   `sin(1-t) * theta`, not `sin((1-t) * theta)`. This is not merely quaternion sign or float
   rounding. Plane turns hide the discrepancy when projecting onto their normal plane;
   pure roll exposes it. Native evaluation is intentionally retained in this prototype.
2. **Visible curve/straight joins are not yet accepted.** Inverted joins show an offset.
   Upstream curve iteration adds a world-Y `3/16` offset; the node model rotates its local
   cross-section. This is a concrete upstream assumption to investigate, not permission to
   change ordinary curve rendering. Native fake-track rasterization also projects onto XZ;
   it must not be described as complete wall-track collision support.
3. Save/exit/reload while on wall/ceiling and actual test-entity contact are not yet implemented
   as acceptance cases. No claim of complete collision or reload support is made.
4. Single carriage on climb / two carriages on roll is not the full two-by-two carriage matrix.
   Native normal mismatch prevents calling roll alignment correct even when a train completes
   the route. All captures and numerical results must be read alongside these failures.

Do not proceed to player placement, passengers or production patching until these gates are
resolved and the unimplemented acceptance cases have explicit results.
