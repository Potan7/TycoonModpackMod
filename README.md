
# Tycoon Modpack Mod

A multiplayer tycoon prototype for Minecraft 1.21.1 and NeoForge. Shop, account,
inventory, and delivery operations run on the server and persist with the world.

## Player commands

- `/tycoon account` — create or view your account. New accounts start with 100 coins.
- `/tycoon open <name>` and `/tycoon close` — open or close your player-run shop.
- `/tycoon shops` — list shops that are currently open.
- `/tycoon sell <price>` — list all food items in your main hand at the per-item price.
- `/tycoon collect <item_id>` — retrieve up to one stack of your listed stock.
- `/tycoon order <item_id> <quantity>` — order up to one stack from the supply service
  for 2 coins per item.
- `/tycoon deliver <shop_name> <item_id> <quantity>` — buy available stock from
  another open shop. Payment is transferred to the shop owner's account and the
  purchased items are delivered directly to the buyer's inventory.

Use namespaced item identifiers such as `minecraft:bread`. The prototype has no
NPCs; sales are player-to-player and all transactions are validated by the server.

## Development

Build with `./gradlew build` using Java 21. NeoForge documentation:
https://docs.neoforged.net/
