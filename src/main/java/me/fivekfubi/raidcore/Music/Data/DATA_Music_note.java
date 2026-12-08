package me.fivekfubi.raidcore.Music.Data;

public class DATA_Music_note {
    public static final int DEFAULT_PITCH = 12;
    public static final float DEFAULT_VOLUME = 1.0f;
    public static final float MIN_VOLUME = 0.1f;
    public static final float MAX_VOLUME = 1.0f;

    public int pitch = DEFAULT_PITCH;
    public float volume = DEFAULT_VOLUME;

    public DATA_Music_note copy(){
        DATA_Music_note copy = new DATA_Music_note();
        copy.pitch = pitch;
        copy.volume = volume;
        return copy;
    }
}