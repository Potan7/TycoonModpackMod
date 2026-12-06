package com.example.examplemod;

import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

public final class TycoonCommands {
    static final long STARTING_BALANCE = 100;
    private static final long ORDER_PRICE = 2;
    private static final int MAX_QUANTITY = 64;

    private TycoonCommands() {
    }

    public static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("tycoon")
                .then(Commands.literal("account").executes(context -> showAccount(context.getSource())))
                .then(Commands.literal("open")
                        .then(Commands.argument("name", StringArgumentType.word())
                                .executes(context -> openShop(context.getSource(), StringArgumentType.getString(context, "name")))))
                .then(Commands.literal("close").executes(context -> closeShop(context.getSource())))
                .then(Commands.literal("shops").executes(context -> listShops(context.getSource())))
                .then(Commands.literal("sell")
                        .then(Commands.argument("price", LongArgumentType.longArg(1, 1_000_000))
                                .executes(context -> listHeldFood(context.getSource(), LongArgumentType.getLong(context, "price")))))
                .then(Commands.literal("collect")
                        .then(Commands.argument("item", StringArgumentType.word())
                                .executes(context -> collectStock(context.getSource(), StringArgumentType.getString(context, "item")))))
                .then(Commands.literal("order")
                        .then(Commands.argument("item", StringArgumentType.word())
                                .then(Commands.argument("quantity", IntegerArgumentType.integer(1, MAX_QUANTITY))
                                        .executes(context -> orderSupplies(context.getSource(),
                                                StringArgumentType.getString(context, "item"),
                                                IntegerArgumentType.getInteger(context, "quantity"))))))
                .then(Commands.literal("deliver")
                        .then(Commands.argument("shop", StringArgumentType.word())
                                .then(Commands.argument("item", StringArgumentType.word())
                                        .then(Commands.argument("quantity", IntegerArgumentType.integer(1, MAX_QUANTITY))
                                                .executes(context -> deliverOrder(context.getSource(),
                                                        StringArgumentType.getString(context, "shop"),
                                                        StringArgumentType.getString(context, "item"),
                                                        IntegerArgumentType.getInteger(context, "quantity")))))));
    }

    private static int showAccount(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        TycoonData data = TycoonData.get(source.getServer());
        TycoonData.Account account = account(data, player);
        data.setDirty();
        source.sendSuccess(() -> Component.literal("Account balance: " + account.balance + " coins."), false);
        return Command.SINGLE_SUCCESS;
    }

    private static int openShop(CommandSourceStack source, String name) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        TycoonData data = TycoonData.get(source.getServer());
        TycoonData.Account owner = account(data, player);
        if (name.length() > 32) {
            return failure(source, "Shop names must be 32 characters or fewer.");
        }
        for (Map.Entry<UUID, TycoonData.Account> entry : data.accounts.entrySet()) {
            if (!entry.getKey().equals(player.getUUID()) && entry.getValue().shopOpen
                    && entry.getValue().shopName.equalsIgnoreCase(name)) {
                return failure(source, "That shop name is already in use.");
            }
        }
        owner.shopName = name;
        owner.shopOpen = true;
        data.setDirty();
        source.sendSuccess(() -> Component.literal("Shop \"" + name + "\" is now open."), false);
        return Command.SINGLE_SUCCESS;
    }

    private static int closeShop(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        TycoonData data = TycoonData.get(source.getServer());
        TycoonData.Account owner = account(data, player);
        if (!owner.shopOpen) {
            return failure(source, "You do not have an open shop.");
        }
        owner.shopOpen = false;
        data.setDirty();
        source.sendSuccess(() -> Component.literal("Your shop is now closed."), false);
        return Command.SINGLE_SUCCESS;
    }

    private static int listShops(CommandSourceStack source) {
        TycoonData data = TycoonData.get(source.getServer());
        StringBuilder shops = new StringBuilder("Open shops:");
        int count = 0;
        for (TycoonData.Account owner : data.accounts.values()) {
            if (owner.shopOpen) {
                shops.append("\n").append(owner.playerName).append(" — ").append(owner.shopName);
                owner.listings.forEach((itemId, listing) -> shops.append("\n  ")
                        .append(itemId).append(": ").append(listing.count)
                        .append(" available at ").append(listing.price).append(" coins each"));
                count++;
            }
        }
        if (count == 0) {
            return failure(source, "There are no open shops.");
        }
        source.sendSuccess(() -> Component.literal(shops.toString()), false);
        return Command.SINGLE_SUCCESS;
    }

    private static int listHeldFood(CommandSourceStack source, long price) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        TycoonData data = TycoonData.get(source.getServer());
        TycoonData.Account owner = account(data, player);
        if (!owner.shopOpen) {
            return failure(source, "Open your shop before listing food.");
        }
        ItemStack held = player.getItemInHand(InteractionHand.MAIN_HAND);
        if (held.isEmpty() || held.getItem().getFoodProperties(held, player) == null) {
            return failure(source, "Hold a food item to list it.");
        }
        String itemId = BuiltInRegistries.ITEM.getKey(held.getItem()).toString();
        int count = held.getCount();
        TycoonData.Listing listing = owner.listings.get(itemId);
        if (listing == null) {
            owner.listings.put(itemId, new TycoonData.Listing(count, price));
        } else {
            if (listing.count > Integer.MAX_VALUE - count) {
                return failure(source, "Your shop cannot store any more of that item.");
            }
            listing.count += count;
            listing.price = price;
        }
        held.shrink(count);
        data.setDirty();
        source.sendSuccess(() -> Component.literal("Listed " + count + " food item(s) for " + price + " coins each."), false);
        return Command.SINGLE_SUCCESS;
    }

    private static int collectStock(CommandSourceStack source, String itemId) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        TycoonData data = TycoonData.get(source.getServer());
        TycoonData.Account owner = account(data, player);
        TycoonData.Listing listing = owner.listings.get(itemId);
        if (listing == null || listing.count <= 0) {
            return failure(source, "You have no listed stock of that item.");
        }
        Item item = findItem(itemId);
        if (item == null) {
            return failure(source, "That item no longer exists.");
        }
        int count = Math.min(listing.count, item.getDefaultMaxStackSize());
        ItemStack stack = new ItemStack(item, count);
        if (!canFit(player, stack)) {
            return failure(source, "Make room in your inventory first.");
        }
        player.getInventory().add(stack);
        listing.count -= count;
        if (listing.count == 0) {
            owner.listings.remove(itemId);
        }
        data.setDirty();
        source.sendSuccess(() -> Component.literal("Collected " + count + " item(s) from your shop."), false);
        return Command.SINGLE_SUCCESS;
    }

    private static int orderSupplies(CommandSourceStack source, String itemId, int quantity) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        TycoonData data = TycoonData.get(source.getServer());
        TycoonData.Account buyer = account(data, player);
        Item item = findItem(itemId);
        if (item == null || item == net.minecraft.world.item.Items.AIR) {
            return failure(source, "Unknown item: " + itemId);
        }
        if (quantity > item.getDefaultMaxStackSize()) {
            return failure(source, "A supply order cannot exceed one item stack.");
        }
        long cost = ORDER_PRICE * quantity;
        if (buyer.balance < cost) {
            return failure(source, "You need " + cost + " coins to order that supply.");
        }
        ItemStack stack = new ItemStack(item, quantity);
        if (!canFit(player, stack)) {
            return failure(source, "Make room in your inventory before placing an order.");
        }
        buyer.balance -= cost;
        player.getInventory().add(stack);
        data.setDirty();
        source.sendSuccess(() -> Component.literal("Supply delivered: " + quantity + " " + itemId + " for " + cost + " coins."), false);
        return Command.SINGLE_SUCCESS;
    }

    private static int deliverOrder(CommandSourceStack source, String shopName, String itemId, int quantity) throws CommandSyntaxException {
        ServerPlayer buyerPlayer = source.getPlayerOrException();
        TycoonData data = TycoonData.get(source.getServer());
        TycoonData.Account buyer = account(data, buyerPlayer);
        TycoonData.Account owner = null;
        UUID ownerId = null;
        for (Map.Entry<UUID, TycoonData.Account> entry : data.accounts.entrySet()) {
            if (entry.getValue().shopOpen && entry.getValue().shopName.equalsIgnoreCase(shopName)) {
                owner = entry.getValue();
                ownerId = entry.getKey();
                break;
            }
        }
        if (owner == null) {
            return failure(source, "No open shop has that name.");
        }
        if (ownerId.equals(buyerPlayer.getUUID())) {
            return failure(source, "You cannot order from your own shop.");
        }
        TycoonData.Listing listing = owner.listings.get(itemId);
        if (listing == null || listing.count < quantity) {
            return failure(source, "That shop does not have enough of this item in stock.");
        }
        Item item = findItem(itemId);
        if (item == null) {
            return failure(source, "That item no longer exists.");
        }
        long total = listing.price * quantity;
        if (buyer.balance < total) {
            return failure(source, "You need " + total + " coins to place that order.");
        }
        if (owner.balance > Long.MAX_VALUE - total) {
            return failure(source, "The shop owner's account cannot accept that payment.");
        }
        ItemStack stack = new ItemStack(item, quantity);
        if (!canFit(buyerPlayer, stack)) {
            return failure(source, "Make room in your inventory before ordering.");
        }
        buyer.balance -= total;
        owner.balance += total;
        listing.count -= quantity;
        if (listing.count == 0) {
            owner.listings.remove(itemId);
        }
        buyerPlayer.getInventory().add(stack);
        data.setDirty();
        source.sendSuccess(() -> Component.literal("Delivery received: " + quantity + " item(s) from " + shopName + " for " + total + " coins."), false);
        ServerPlayer onlineOwner = source.getServer().getPlayerList().getPlayer(ownerId);
        if (onlineOwner != null) {
            onlineOwner.sendSystemMessage(Component.literal("Your shop delivered " + quantity + " item(s) to " + buyerPlayer.getGameProfile().getName() + " for " + total + " coins."));
        }
        return Command.SINGLE_SUCCESS;
    }

    private static TycoonData.Account account(TycoonData data, ServerPlayer player) {
        TycoonData.Account account = data.accounts.computeIfAbsent(player.getUUID(), ignored -> new TycoonData.Account());
        account.playerName = player.getGameProfile().getName();
        return account;
    }

    private static Item findItem(String itemId) {
        ResourceLocation id = ResourceLocation.tryParse(itemId.toLowerCase(Locale.ROOT));
        return id == null ? null : BuiltInRegistries.ITEM.getOptional(id).orElse(null);
    }

    private static boolean canFit(ServerPlayer player, ItemStack stack) {
        int capacity = 0;
        for (int slot = 0; slot < 36; slot++) {
            ItemStack current = player.getInventory().getItem(slot);
            if (current.isEmpty()) {
                capacity += stack.getMaxStackSize();
            } else if (ItemStack.isSameItemSameComponents(current, stack)) {
                capacity += current.getMaxStackSize() - current.getCount();
            }
            if (capacity >= stack.getCount()) {
                return true;
            }
        }
        return false;
    }

    private static int failure(CommandSourceStack source, String message) {
        source.sendFailure(Component.literal(message));
        return 0;
    }
}
