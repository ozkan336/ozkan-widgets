package com.ozkan.widgets.egg;

import android.content.Context;

/** TimerActivity'nin yumurta widget'ına erişimi (paket dışından). */
public final class EggBridge {
    private EggBridge() {}

    public static final class Start {
        public final int seconds;
        public final String label;

        Start(int seconds, String label) {
            this.seconds = seconds;
            this.label = label;
        }
    }

    /** Durumu kaydeder, widget'ı günceller; Saat'e gidecek süre ve etiketi döner. */
    public static Start start(Context c, String mode, String eggId) {
        int i = EggTimer.index(eggId);
        if (i < 0 || !EggTimer.validMode(mode)) return null;
        EggTimer.start(c, mode, i);
        EggTimer.updateAll(c);
        return new Start(EggTimer.seconds(mode, i), EggTimer.NAMES[i]);
    }

    public static void stop(Context c) {
        EggTimer.backToPick(c);
        EggTimer.updateAll(c);
    }
}
