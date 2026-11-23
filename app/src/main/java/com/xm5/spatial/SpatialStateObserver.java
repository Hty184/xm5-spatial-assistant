package com.xm5.spatial;

import androidx.annotation.RequiresApi;
import android.media.AudioManager;
import android.media.Spatializer;

import java.util.concurrent.Executor;

/** API 33+ only observer. MainActivity loads this class only on supported Android versions. */
@RequiresApi(33)
final class SpatialStateObserver {
    private final Spatializer spatializer;
    private final Spatializer.OnSpatializerStateChangedListener stateListener;
    private final Spatializer.OnHeadTrackerAvailableListener trackerListener;

    SpatialStateObserver(AudioManager audioManager, Executor executor, Runnable onChanged) {
        spatializer = audioManager.getSpatializer();
        stateListener = new Spatializer.OnSpatializerStateChangedListener() {
            @Override
            public void onSpatializerEnabledChanged(Spatializer spatializer, boolean enabled) {
                onChanged.run();
            }

            @Override
            public void onSpatializerAvailableChanged(Spatializer spatializer, boolean available) {
                onChanged.run();
            }
        };
        trackerListener = (spatializer, available) -> onChanged.run();
        spatializer.addOnSpatializerStateChangedListener(executor, stateListener);
        spatializer.addOnHeadTrackerAvailableListener(executor, trackerListener);
    }

    void close() {
        spatializer.removeOnSpatializerStateChangedListener(stateListener);
        spatializer.removeOnHeadTrackerAvailableListener(trackerListener);
    }
}
