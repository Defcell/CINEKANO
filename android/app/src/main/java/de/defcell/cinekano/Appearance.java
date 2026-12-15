package de.defcell.cinekano;

import android.app.Activity;
import android.content.Context;

/** The Compose smartphone app has one fixed OLED brand palette. */
final class Appearance {
    record Palette(String name,int primary,int secondary,int style){}
    static final Palette[] PALETTES={new Palette("CINEKANO",0xfffb7185,0xff831843,R.style.Palette_Ocean)};
    static int index(Context c){return 0;}
    static Palette current(Context c){return PALETTES[0];}
    static void apply(Activity a){Palette p=current(a);a.getTheme().applyStyle(p.style(),true);MainActivity.ACCENT=p.primary();MainActivity.PURPLE=p.secondary();}
}
