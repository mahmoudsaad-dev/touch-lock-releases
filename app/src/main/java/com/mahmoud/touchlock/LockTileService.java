package com.mahmoud.touchlock;

import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.os.Handler;
import android.os.Looper;
import android.graphics.drawable.Icon;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

public class LockTileService extends TileService {

    @Override
    public void onStartListening() {
        super.onStartListening();
        updateTile();
    }

    @Override
    public void onClick() {
        super.onClick();
        boolean locked = Prefs.locked(this);
        Intent i = new Intent(this, LockService.class)
                .setAction(locked ? LockService.ACTION_UNLOCK : LockService.ACTION_LOCK);
        startForegroundService(i);
        new Handler(Looper.getMainLooper()).postDelayed(new Runnable() {
            @Override
            public void run() {
                updateTile();
            }
        }, 400);
    }

    private void updateTile() {
        Tile tile = getQsTile();
        if (tile == null) {
            return;
        }
        boolean locked = Prefs.locked(this);
        tile.setState(locked ? Tile.STATE_ACTIVE : Tile.STATE_INACTIVE);
        tile.setLabel("قفل اللمس");
        tile.setIcon(Icon.createWithResource(this, R.drawable.ic_lock));
        tile.updateTile();
    }
}
