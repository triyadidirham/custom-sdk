/*
 * SPDX-FileCopyrightText: 2026 The LineageOS Project
 * SPDX-License-Identifier: Apache-2.0
 */
package org.lineageos.platform.internal.health.ccprovider;

/** Pure wall-clock policy. This provider uses only the charging-limit HAL. */
public final class ScheduledLimitPolicy {
    /** Reserve ample time for 80% to full under reduced power or temperature. */
    public static final long RESUME_LEAD_MS = 4L * 60 * 60 * 1000;
    public static final int HOLD_PERCENT = 80;

    public static final class Decision {
        public final int limit;
        public final long nextWakeTime;

        Decision(int limit, long nextWakeTime) {
            this.limit = limit;
            this.nextWakeTime = nextWakeTime;
        }
    }

    private ScheduledLimitPolicy() {}

    public static Decision evaluate(long now, long start, long target) {
        if (target <= now || target <= start) {
            return new Decision(100, 0);
        }
        final long resume = Math.max(start, target - RESUME_LEAD_MS);
        if (now < start) {
            return new Decision(100, start);
        }
        if (now < resume) {
            return new Decision(HOLD_PERCENT, resume);
        }
        return new Decision(100, target);
    }
}
