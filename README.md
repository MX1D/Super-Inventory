# Super Inventory

A Fabric mod that adds 300 slots to the player inventory, all in one screen with your armour, crafting grid and recipe book.

![The inventory after sorting](docs/inventory.png)

## Features

- 300 extra slots next to the normal 36.
- Search by name and a sort button for the extra slots.
- Once the normal inventory is full, picked up items go into the extra slots.
- Shift-click moves items between the normal and the extra slots.
- The screen fits itself to your window, with 16 to 20 columns and as many rows as there is room for. The rest scrolls.

## Requirements

- Minecraft 26.3
- Fabric Loader 0.20.1 or newer
- Fabric API
- Fabric Language Kotlin 1.14.4+kotlin.2.5.0 or newer

The server and the client both need it. On a server without the mod you get the normal inventory.

## Install

Put `Super_Inventory-1.0.0.jar` and the two other mods in the `mods` folder. It opens with the normal inventory key, there are no other keys, commands or settings.

## Good to know

- The extra slots drop when you die, unless `keep_inventory` is on.
- Creative mode keeps its own screen, so you can't get to the extra slots there.
- The recipe book only counts items in the normal inventory.
- Not tested together with other inventory mods.

## Building

Needs Java 25.

```
./gradlew build       # jar in build/libs, runs the tests
./gradlew runClient
```

## License

MIT
