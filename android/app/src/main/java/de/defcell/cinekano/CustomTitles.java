package de.defcell.cinekano;

import android.content.Context;
import de.defcell.cinekano.core.ContentIds;

final class CustomTitles {
    private static final String STORE = "custom_titles";

    private CustomTitles() {}

    static String get(Context context, String url) {
        String key = ContentIds.seriesKey(url);
        return key.isEmpty() ? "" : context.getSharedPreferences(STORE, Context.MODE_PRIVATE)
            .getString(key, "");
    }

    static void set(Context context, String url, String name) {
        String key = ContentIds.seriesKey(url);
        if (key.isEmpty()) return;
        var editor = context.getSharedPreferences(STORE, Context.MODE_PRIVATE).edit();
        if (name.isBlank()) editor.remove(key);
        else editor.putString(key, name.trim());
        editor.apply();
    }
}
