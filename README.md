# Delta Knives (Fabric 1.21.11, client-only)

Visual-only port of the Delta Force Melee Pack. Nothing is sent to the server and no items are added,
so it works on any server (Minemen, MCPVP, ...). Damage and hitboxes are untouched.

## Keys (rebindable in Controls, category "Delta Knives")
- K  equip a knife, press again for the next knife (11 knives)
- H  inspect
- O  put the knife away (back to the normal hand)
- Left click  melee_1 / melee_2 (alternating, same as the pack's script)
- Right click melee_3
Draw, inspect and attack sounds from the pack play locally.

## Build with GitHub
1. Create a new GitHub repository and upload everything in this folder (including the hidden .github folder).
2. Open the Actions tab. The "Build mod" workflow runs on every push (or press "Run workflow").
3. When it finishes, download the "delta-knives" artifact. The jar inside goes in your mods folder
   with Fabric Loader 0.18.1+ and Fabric API for 1.21.11.

## Position tuning
On first launch the mod writes `config/deltaknives.json` (x, y, z in blocks, rotX/rotY/rotZ in degrees, scale).
Edit it while the game runs and press K to reload.

## Licence
Models, textures, animations and sounds belong to LesRaisins Studio (All Rights Reserved).
Personal use only. Do not upload or redistribute this mod or its jar.
