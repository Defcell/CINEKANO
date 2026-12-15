package de.defcell.cinekano;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.Window;

final class Dialogs {
    static AlertDialog.Builder builder(Context context){return new AlertDialog.Builder(context){@Override public AlertDialog create(){AlertDialog dialog=super.create();dialog.setOnShowListener(d->{Window window=dialog.getWindow();if(window!=null){GradientDrawable surface=new GradientDrawable();surface.setColor(0xff141414);surface.setCornerRadius(24*context.getResources().getDisplayMetrics().density);surface.setStroke(1,0xff30303a);window.setBackgroundDrawable(surface);}for(int which:new int[]{AlertDialog.BUTTON_POSITIVE,AlertDialog.BUTTON_NEGATIVE,AlertDialog.BUTTON_NEUTRAL}){android.widget.Button button=dialog.getButton(which);if(button!=null){button.setAllCaps(false);button.setTextColor(Appearance.current(context).primary());button.setMinHeight((int)(48*context.getResources().getDisplayMetrics().density));}}});return dialog;}};}
}
