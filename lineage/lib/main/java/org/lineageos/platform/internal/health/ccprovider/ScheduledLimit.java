/*
 * SPDX-FileCopyrightText: 2026 The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */
package org.lineageos.platform.internal.health.ccprovider;

import static lineageos.health.HealthInterface.MODE_AUTO;
import static lineageos.health.HealthInterface.MODE_MANUAL;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Handler;
import android.util.Log;

import org.lineageos.platform.internal.R;

import vendor.lineage.health.ChargingControlSupportedMode;
import vendor.lineage.health.IChargingControl;

import java.io.PrintWriter;

/** Scheduled charging via a firmware charge threshold, never bypass or input_suspend. */
public final class ScheduledLimit extends Limit {
    private static final String ACTION_WAKE =
            "org.lineageos.platform.internal.health.SCHEDULED_LIMIT_WAKE";
    private static final String EXTRA_GENERATION = "generation";
    private final AlarmManager mAlarmManager;
    private final PendingIntent mWakeIntent;
    private final Handler mHandler;
    private final Runnable mReevaluate;
    private final BroadcastReceiver mWakeReceiver;
    private long mNextWake;
    private int mGeneration;

    public ScheduledLimit(IChargingControl chargingControl, Context context, Handler handler,
            Runnable reevaluate) {
        super(chargingControl, context);
        mHandler = handler;
        mReevaluate = reevaluate;
        mAlarmManager = context.getSystemService(AlarmManager.class);
        Intent wake = new Intent(ACTION_WAKE).setPackage(context.getPackageName());
        mWakeIntent = PendingIntent.getBroadcast(context, 0, wake,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        mWakeReceiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context ignored, Intent intent) {
                if (!ACTION_WAKE.equals(intent.getAction())) {
                    return;
                }
                final int generation = intent.getIntExtra(EXTRA_GENERATION, -1);
                mHandler.post(() -> {
                    if (isEnabled && generation == mGeneration && mNextWake != 0
                            && System.currentTimeMillis() >= mNextWake) {
                        mNextWake = 0;
                        mReevaluate.run();
                    }
                });
            }
        };
        context.registerReceiver(mWakeReceiver, new IntentFilter(ACTION_WAKE),
                Context.RECEIVER_NOT_EXPORTED);
    }

    @Override
    public boolean isSupported() {
        return mContext.getResources().getBoolean(R.bool.config_chargingControlScheduleWithLimit)
                && mAlarmManager != null
                && isHALModeSupported(ChargingControlSupportedMode.LIMIT);
    }

    @Override
    public boolean isChargingControlModeSupported(int mode) {
        return mode == MODE_AUTO || mode == MODE_MANUAL;
    }

    @Override
    public boolean requiresBatteryLevelMonitoring() {
        // A scheduled threshold is meaningful only while physically plugged in.
        return false;
    }

    @Override
    protected boolean onBatteryChanged(float batteryPct, long startTime, long targetTime,
            int configMode) {
        if (configMode != MODE_AUTO && configMode != MODE_MANUAL) {
            return false;
        }
        ScheduledLimitPolicy.Decision decision = ScheduledLimitPolicy.evaluate(
                System.currentTimeMillis(), startTime, targetTime);
        if (!setChargingLimit(decision.limit)) {
            cancelWake();
            return false;
        }
        if (!scheduleWake(decision.nextWakeTime)) {
            // Do not strand the battery at the holding threshold without a wake alarm.
            setChargingLimit(100);
            return false;
        }
        return true;
    }

    private void cancelWake() {
        ++mGeneration;
        mNextWake = 0;
        if (mAlarmManager != null) {
            mAlarmManager.cancel(mWakeIntent);
        }
    }

    private boolean scheduleWake(long when) {
        if (when == mNextWake) {
            return true;
        }
        cancelWake();
        if (when == 0) {
            return true;
        }
        if (mAlarmManager == null) {
            return false;
        }
        Intent wake = new Intent(ACTION_WAKE).setPackage(mContext.getPackageName())
                .putExtra(EXTRA_GENERATION, mGeneration);
        PendingIntent operation = PendingIntent.getBroadcast(mContext, 0, wake,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        try {
            // A conservative four-hour lead tolerates a non-exact Doze wake.
            mAlarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, when, operation);
            mNextWake = when;
            return true;
        } catch (RuntimeException e) {
            Log.e(TAG, "Failed to schedule charging limit wakeup", e);
            cancelWake();
            return false;
        }
    }

    @Override
    protected void onReset() {
        cancelWake();
        super.onReset();
    }

    public void close() {
        cancelWake();
        mContext.unregisterReceiver(mWakeReceiver);
    }

    @Override
    public void dump(PrintWriter pw) {
        super.dump(pw);
        pw.println("  scheduled next wake: " + mNextWake);
    }
}
