package com.example.examplemod;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;

public class TycoonData extends SavedData {
    private static final String DATA_NAME = "tycoonmodpack_data";
    private static final Factory<TycoonData> FACTORY = new Factory<>(TycoonData::new, TycoonData::load, DataFixTypes.LEVEL);

    final Map<UUID, Account> accounts = new HashMap<>();

    public static TycoonData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(FACTORY, DATA_NAME);
    }

    private static TycoonData load(CompoundTag tag, HolderLookup.Provider registries) {
        TycoonData data = new TycoonData();
        CompoundTag storedAccounts = tag.getCompound("accounts");
        for (String key : storedAccounts.getAllKeys()) {
            try {
                UUID id = UUID.fromString(key);
                CompoundTag storedAccount = storedAccounts.getCompound(key);
                Account account = new Account();
                account.balance = storedAccount.getLong("balance");
                account.playerName = storedAccount.getString("playerName");
                account.shopName = storedAccount.getString("shopName");
                account.shopOpen = storedAccount.getBoolean("shopOpen");

                CompoundTag storedListings = storedAccount.getCompound("listings");
                for (String itemId : storedListings.getAllKeys()) {
                    CompoundTag storedListing = storedListings.getCompound(itemId);
                    int count = storedListing.getInt("count");
                    long price = storedListing.getLong("price");
                    if (count > 0 && price > 0) {
                        account.listings.put(itemId, new Listing(count, price));
                    }
                }
                data.accounts.put(id, account);
            } catch (IllegalArgumentException ignored) {
                // Ignore invalid player identifiers in saved data.
            }
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        CompoundTag storedAccounts = new CompoundTag();
        accounts.forEach((id, account) -> {
            CompoundTag storedAccount = new CompoundTag();
            storedAccount.putLong("balance", account.balance);
            storedAccount.putString("playerName", account.playerName);
            storedAccount.putString("shopName", account.shopName);
            storedAccount.putBoolean("shopOpen", account.shopOpen);

            CompoundTag storedListings = new CompoundTag();
            account.listings.forEach((itemId, listing) -> {
                CompoundTag storedListing = new CompoundTag();
                storedListing.putInt("count", listing.count);
                storedListing.putLong("price", listing.price);
                storedListings.put(itemId, storedListing);
            });
            storedAccount.put("listings", storedListings);
            storedAccounts.put(id.toString(), storedAccount);
        });
        tag.put("accounts", storedAccounts);
        return tag;
    }

    static final class Account {
        long balance = TycoonCommands.STARTING_BALANCE;
        String playerName = "";
        String shopName = "";
        boolean shopOpen;
        final Map<String, Listing> listings = new HashMap<>();
    }

    static final class Listing {
        int count;
        long price;

        Listing(int count, long price) {
            this.count = count;
            this.price = price;
        }
    }
}
