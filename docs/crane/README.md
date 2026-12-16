# Standalone service crane • P01 review

Owner scope: console attached to one pillar and four permanently mounted arms.
No individual arm recipes, inventory slots, mandatory slab, garage, Docking Controller,
hopper, Digger or Cart. Existing main registrations and saves are untouched.
This is a placement proposal and Java contract only. No block, hammer hook,
structure NBT, rendered asset, saved state or gameplay is installed by this change.

## Geometry and provenance

Private Heavy-Service-Crane-P01.bbmodel is a derived review copy. See sources.json
for SHA-256 of the R37 frame, four R37 preflight models and result. Neither the
old R22 garage nor the provisional R38 capacitor is part of this assembly.
Keep source assets private pending redistribution review. Retained the original
arm transforms, joined shared parent UUIDs, shared identical texture data with
matching UV dimensions, namespaced animation clips and shortened two internal
conduits at ground level (lower Y 11.84 to 16). No platform.

Blockbench Web 5.2.4, rest pose: 467 cubes, 1909 meshes, 98 groups, 24 clips.
Bounds XYZ [-43,55.805] [16,103.62] [-76,92]. 13 embedded PNGs loaded.
uv.json lists dimensions, hashes and face counts. 291108 faces, no missing
or out-of-range UVs. Review four near-degenerate UV triangles before export:
R21.{L1,L2,R1,R2}.GUARD.SHOULDER_SCOOP.SEAT_0, vertices 52/56/90.
No Minecraft texture or animation validation yet.

| Fixed arm | Pivot XYZ | Rotation XYZ degrees | Rail cell XYZ |
|---|---|---|---|
| L1 laser | -32.8,68,-31.9 | 180,0,0 | 0,3,3 |
| L2 socket | -32.8,68,48 | 180,0,0 | 0,3,8 |
| R1 gripper | 48.8,68,-31.9 | 180,180,0 | 5,3,3 |
| R2 torch | 48.8,68,48 | 180,180,0 | 5,3,8 |

Each saddle shares its arm's X/Z at Y 69.3. The two forward tools extend
toward -Z and the rear pair toward +Z. Keep independent joint groups and pivots.
R37 Digger as gauge only: X [-10.35,26.35] leaves at least 4.23 model units
laterally to resting arms. Swept clearance remains unverified.

## Proposed build in local coordinates

16 units per block. Floor each component of (position - (-40,16,-88))/16.
+X east, +Z south. Eight feet project to X 0,5 and Z 1,4,7,10.
Console with ties spans X 43.56..53.16, Y 16..28.48, Z -9.64..-2.024.
It projects to (5,0,5) against the pillar at (5,0,4), facing +Z.
Keep (5,0,6) and (5,1,6) open. Strike the exposed redstone face with the
IE engineer's hammer. Rotate around that trigger in 90 degree steps
south, west, north, east. Reject vertical clicks, unloaded cells, missing
parts, wrong rotation and obstructions before any writes.

| Y | X | Z | Proposed IE input | Count |
|---|---|---|---|---:|
| 0 | 0,5 | 1,4,7,10 | heavy engineering | 8 |
| 0 | 5 | 5 | redstone engineering | 1 |
| 1 and 2 | 0,5 | 1,4,7,10 | standard steel scaffolding | 8 each |
| 3 | 0,5 | 1..10 | light engineering | 20 |
| 3 | 1..4 | 1,10 | light engineering | 8 |
| 4 | 0,5 | 9 | heavy engineering | 2 |
| 4 | 1..4 | 9 | light engineering | 4 |

These 59 inputs abstract the feet, columns, rails and upper bridge.
Reserve all other 445 cells in X -1..5, Y 0..5, Z 0..11 as air for
overhang and access. This conservative box is a design choice, not a collision mesh.

## Reference and acceptance

IE 1.21.1-12.4.2-194 HammerItem and TemplateMultiblock informed the trigger
and rotated pattern. [Structures](https://github.com/BluSunrize/ImmersiveEngineering/tree/1.21.1/src/main/resources/data/immersiveengineering/structure/multiblocks)
use 38 non-air cells for Crusher, 77 for Arc Furnace and separate 39+29
patterns for Excavator and wheel. [Component crafting](https://github.com/BluSunrize/ImmersiveEngineering/tree/1.21.1/src/generated/resources/data/immersiveengineering/recipe/crafting)
is separate (heavy engineering yields 4, standard steel scaffolding 6).
No IE templates or code copied.

Run Gradle check or craneContractTest on Java 21. The pure test covers
four rotations, all 236 single omissions and 1780 individual obstructions,
wrong tool/face, unloaded input, mounts and one restoration per formation instance.
Before runtime acceptance, test both unformed and formed textures after resource
reload and world restart, console reopening, server-side atomic formation,
rotation and chunk boundaries, repeated dismantling across saves with exactly
one restoration of original block states and no extra drops. The in-memory
contract cannot establish these properties in Minecraft.
