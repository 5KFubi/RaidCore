package me.fivekfubi.raidcore.Executable.Data;

import java.util.function.Predicate;
import java.util.regex.Pattern;

public record DATA_Executable_slot(String key, Predicate<String> validator, boolean positional) {

    public static final Pattern INTEGER_PATTERN = Pattern.compile("-?\\d+");
    public static final Pattern NUMBER_PATTERN = Pattern.compile("-?\\d+(\\.\\d+)?");
    public static final Pattern COORDINATE_PATTERN = Pattern.compile("[~^](-?\\d+(\\.\\d+)?)?|-?\\d+(\\.\\d+)?");

    public static final Predicate<String> ANY = val -> true;
    public static final Predicate<String> INTEGER = val -> INTEGER_PATTERN.matcher(val).matches();
    public static final Predicate<String> NUMBER = val -> NUMBER_PATTERN.matcher(val).matches();
    public static final Predicate<String> NUMBER_OR_PLACEHOLDER = val -> NUMBER.test(val) || val.indexOf('%') != -1;
    public static final Predicate<String> COORDINATE = val -> COORDINATE_PATTERN.matcher(val).matches() || val.indexOf('%') != -1;

    public static DATA_Executable_slot positional_slot(String key, Predicate<String> validator) {
        return new DATA_Executable_slot(key, validator, true);
    }

    public static DATA_Executable_slot keyed_slot(String key) {
        return new DATA_Executable_slot(key, ANY, false);
    }
}