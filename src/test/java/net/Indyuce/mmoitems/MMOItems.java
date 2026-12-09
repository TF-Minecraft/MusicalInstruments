package net.Indyuce.mmoitems;

import org.bukkit.inventory.ItemStack;

import java.util.function.Function;

/** Stands in for the MMOItems entry point that ItemResolver reaches through reflection. */
public final class MMOItems {

    public static MMOItems plugin;
    public static Function<ItemStack, Object> typeName = item -> null;
    public static Function<ItemStack, Object> id = item -> null;

    private final Object types;
    private final Object items;

    public MMOItems(Object types, Object items) {
        this.types = types;
        this.items = items;
    }

    public Object getTypes() {
        return types;
    }

    public Object getItems() {
        return items;
    }

    public static String getTypeName(ItemStack item) {
        return (String) typeName.apply(item);
    }

    public static String getID(ItemStack item) {
        return (String) id.apply(item);
    }
}
