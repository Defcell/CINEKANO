package de.defcell.cinekano;

import android.content.Context;

enum PhoneBrand {
    BLUE("Blue", 0xff202d38, 0xff0c1218, 0xff384959, 0xff6a89a7, 0xff88bdf2, 0xffbdddfc),
    CHOCOLATE("Chocolate", 0xff261606, 0xff100802, 0xff38240d, 0xff713600, 0xffc05800, 0xfffdfbd4),
    DARK_BLUE("Dark Blue", 0xff181859, 0xff080726, 0xff0f0e47, 0xff272757, 0xff505081, 0xff8686ac),
    GREEN("Green", 0xff182b1e, 0xff0a140d, 0xff253d2c, 0xff2e6f40, 0xff68ba7f, 0xffcfffDC),
    PURPLE("Purple", 0xff240836, 0xff0f0317, 0xff9400d3, 0xffd8bfd8, 0xffed80e9, 0xffd3d3ff),
    RED("Red", 0xff2b040b, 0xff120003, 0xff38000a, 0xff9b1313, 0xffcd1c18, 0xffffa896);

    final String label;
    final int top, background, surface, secondary, accent, text;

    PhoneBrand(String label, int top, int background, int surface, int secondary, int accent, int text) {
        this.label = label;
        this.top = top;
        this.background = background;
        this.surface = surface;
        this.secondary = secondary;
        this.accent = accent;
        this.text = text;
    }

    static PhoneBrand read(Context context) {
        String saved = context.getSharedPreferences("preferences", Context.MODE_PRIVATE)
            .getString("phone_brand", BLUE.name());
        try {
            return valueOf(saved);
        } catch (IllegalArgumentException | NullPointerException ignored) {
            return BLUE;
        }
    }

    String assetFolder() {
        return "phone_brand/" + name().toLowerCase(java.util.Locale.ROOT);
    }

    void save(Context context) {
        context.getSharedPreferences("preferences", Context.MODE_PRIVATE).edit()
            .putString("phone_brand", name()).apply();
    }
}
