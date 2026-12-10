package me.fivekfubi.raidcore.Recipe.Data;

public class DATA_Recipe_view {
    public final DATA_Recipe recipe;
    public final String station;
    public final String[] keys = new String[9];   // ingredient key per 3x3 slot, null = empty
    public String role = "Result";                // Result | Returned | Ingredient

    public DATA_Recipe_view(DATA_Recipe recipe, String station) {
        this.recipe = recipe;
        this.station = station;
    }
}