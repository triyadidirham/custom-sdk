/* SPDX-License-Identifier: Apache-2.0 */
package org.lineageos.platform.internal.health.ccprovider;

public final class ScheduledLimitPolicyTest {
    private static void check(long now, long start, long target, int limit, long next) {
        ScheduledLimitPolicy.Decision decision = ScheduledLimitPolicy.evaluate(now, start, target);
        if (decision.limit != limit || decision.nextWakeTime != next) {
            throw new AssertionError("now=" + now + " start=" + start + " target="
                    + target + " expected " + limit + "/" + next + " got "
                    + decision.limit + "/" + decision.nextWakeTime);
        }
    }

    public static void main(String[] args) {
        final long hour = 60L * 60 * 1000;
        final long start = 10 * hour;
        final long target = 20 * hour;
        final long resume = 16 * hour;
        check(9 * hour, start, target, 100, start);
        check(start, start, target, 80, resume);
        check(resume - 1, start, target, 80, resume);
        check(resume, start, target, 100, target);
        check(target - 1, start, target, 100, target);
        check(target, start, target, 100, 0);
        check(10 * hour, start, start + 2 * hour, 100, start + 2 * hour);
        check(9 * hour, start, start, 100, 0);
        System.out.println("ScheduledLimitPolicyTest PASS (8 boundaries)");
    }
}
