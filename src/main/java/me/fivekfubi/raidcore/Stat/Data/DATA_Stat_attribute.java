package me.fivekfubi.raidcore.Stat.Data;

import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;

public class DATA_Stat_attribute {
    public Attribute attribute = null;
    public NamespacedKey key = null;
    public AttributeModifier.Operation operation = AttributeModifier.Operation.ADD_SCALAR;
    public DATA_Stat_formula amount = null;
}
