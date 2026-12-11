package me.fivekfubi.raidcore.Recipe.Data;

public class DATA_Recipe_view {
    public final DATA_Recipe recipe;
    public final String station;   // inventory-crafting | crafting-table | anvil | furnace | smoker | stonecutter | smithing-table | brewing-stand
    public final DATA_Recipe_ingredient[] cells = new DATA_Recipe_ingredient[9];   // 3x3 grid, null = empty cell
    public DATA_Recipe_ingredient side = null;   // left column slot: smithing template / stonecutter input
    public String role = "Result";               // Result | Returned | Ingredient

    public DATA_Recipe_view(DATA_Recipe recipe, String station) {
        this.recipe = recipe;
        this.station = station;
    }
}