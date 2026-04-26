# VS x TechReborn Compat

A small compatibility mod that fixes [TechReborn issue #3293](https://github.com/TechReborn/TechReborn/issues/3293):

> RebornCore (TechReborn) machine GUIs cannot be opened — or close immediately —
> when placed on a Valkyrien Skies / Eureka! ship.

- **Minecraft:** 1.20.1
- **Loader:** Fabric (Quilt compatible)
- **Hard deps:** Valkyrien Skies 2 (>= 2.3.0-beta.10), RebornCore

## What was broken

`reborncore.common.screen.builder.ScreenHandlerBuilder#isUsable` builds the
`canUse(Player)` predicate that vanilla calls every tick on an open container.
The original implementation is:

```java
private Predicate<PlayerEntity> isUsable(MachineBaseBlockEntity blockEntity) {
    return playerEntity ->
        blockEntity.getWorld().getBlockEntity(blockEntity.getPos()) == blockEntity
        && playerEntity.getPos().distanceTo(Vec3d.of(blockEntity.getPos())) < 16;
}
```

The distance is computed with `Vec3d#distanceTo(Vec3d)`. That bypasses the
ship-aware path Valkyrien Skies installs via its mixin into
`Player#distanceToSqr`. When the block entity sits inside a ship's shipyard
(several million blocks from the player on the world grid), the raw Vec3d
distance is huge, `canUse` returns false on the very first server tick,
and the GUI is force-closed before the player can interact with it.

Other mods on the same ship work because their containers either:
- use vanilla `ContainerLevelAccess.create(level, pos)` (which goes through
  `Player#distanceToSqr` and is correctly intercepted by VS), or
- compute the distance in a way that already uses `squaredDistanceTo` /
  `distanceToSqr`.

RebornCore's hand-rolled `Vec3d.distanceTo` slips through every interception
point VS provides.

## The fix

A single Mixin overwrites `ScreenHandlerBuilder#isUsable` with a VS-aware
implementation that calls `VSGameUtilsKt.squaredDistanceToInclShips`:

```java
return player -> {
    BlockPos pos = blockEntity.getBlockPos();
    if (blockEntity.getLevel().getBlockEntity(pos) != blockEntity) return false;
    double distSq = VSGameUtilsKt.squaredDistanceToInclShips(
        player, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
    return distSq < 16.0 * 16.0;
};
```

`squaredDistanceToInclShips` is the official VS2 helper for exactly this
case: when the player is mounted to a ship, the player's position is
re-mapped into ship-local space before the distance is computed, so the
result reflects what the player actually sees on screen.

Behavior off-ship is unchanged: when no ship is involved, the helper falls
through to the same coordinates the original code used (block-corner +
0.5 = block center).

See `common/src/main/java/org/valkyrienskies/vs_template/mixin/MixinRebornScreenHandlerBuilder.java`.

## Building

```bash
./gradlew build
```

Output: `fabric/build/libs/vs-techreborn-compat-<version>.jar` (~700 KB,
includes the `architectury-fabric` and `mixinextras-fabric` jars in
`META-INF/jars/`).

Drop the jar into `mods/`. No config, no commands.

> **Note on Gradle:** the wrapper is pinned to Gradle 8.5. Loom 1.3.355
> silently emits an empty (~261-byte) jar on Gradle 8.6+; if you bump
> Gradle, also bump `dev.architectury.loom` to a newer release.

## Notes

- The internal package is still `org.valkyrienskies.vs_template.*` because the
  project was forked from the official VS Addon template; renaming the
  package would require moving every source file but has no effect on
  loading. The mod id (`vs_techreborn_compat`) and all resource paths have
  been corrected.
- This is a one-mixin overwrite — if RebornCore upstream rewrites
  `isUsable` to use a ship-aware distance call, this mod becomes redundant
  and should be removed.
