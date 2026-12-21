package com.buddyapps.aod;

import android.content.Context;
import android.util.TypedValue;

final class Ui {
    static int dp(Context ctx, float v) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, v, ctx.getResources().getDisplayMetrics()));
    }
}
