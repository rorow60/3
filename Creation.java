package dev.customcreations;

import org.bukkit.Material;

import java.util.Map;

/** One custom model (weapon, tool, rod, furniture, pet, chest) + its baked animations. */
public record Creation(String id, String name, Kind kind, Material base, Map<String, Anim> anims) {

    /** Baked animation: model ids are "<id>__<key>_<frame>", one frame every `interval` ticks. */
    public record Anim(String key, int frames, int interval) {}

    public enum Kind {
        WEAPON, TOOL, ROD, FURNITURE, PET, CHEST;

        public static Kind parse(String s) {
            return valueOf(s.trim().toUpperCase(java.util.Locale.ROOT));
        }

        /** Placed in the world as an armor stand instead of being held. */
        public boolean placeable() {
            return this == FURNITURE || this == PET || this == CHEST;
        }
    }
}
