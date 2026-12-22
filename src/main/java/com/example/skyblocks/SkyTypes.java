package com.example.skyblocks;

import com.noodlegamer76.shadered.client.util.SkyblockType;
import com.noodlegamer76.shadered.item.SkyblockItemTypes;

/**
 * Translates between our sky index (position in SkyNames.NAMES) and Shadered's enums - looked up once, then kept (it's
 * asked often: building each name anew and comparing it with every one, each time, cost time and memory).
 */
public final class SkyTypes {
    private static SkyblockType[] types;
    private static SkyblockItemTypes[] items;
    private static java.util.Map<SkyblockType, Integer> indices;

    public static SkyblockType type(int index) {
        SkyblockType[] t = types;
        if (t == null) {
            t = new SkyblockType[SkyNames.NAMES.length];
            for (int i = 0; i < t.length; i++) {
                t[i] = SkyblockType.valueOf(SkyNames.enumName(i));
            }
            types = t;
        }
        return t[index];
    }

    public static SkyblockItemTypes itemType(int index) {
        SkyblockItemTypes[] t = items;
        if (t == null) {
            t = new SkyblockItemTypes[SkyNames.NAMES.length];
            for (int i = 0; i < t.length; i++) {
                t[i] = SkyblockItemTypes.valueOf(SkyNames.enumName(i));
            }
            items = t;
        }
        return t[index];
    }

    /** Our sky index for a Shadered sky type, or -1 if it is one of Shadered's own. */
    public static int index(SkyblockType type) {
        if (type == null) {
            return -1;
        }
        java.util.Map<SkyblockType, Integer> m = indices;
        if (m == null) {
            m = new java.util.EnumMap<>(SkyblockType.class);
            for (int i = 0; i < SkyNames.NAMES.length; i++) {
                for (SkyblockType t : SkyblockType.values()) {
                    if (t.name().equals(SkyNames.enumName(i))) {
                        m.put(t, i);
                    }
                }
            }
            indices = m;
        }
        Integer i = m.get(type);
        return i == null ? -1 : i;
    }

    private SkyTypes() {}
}
