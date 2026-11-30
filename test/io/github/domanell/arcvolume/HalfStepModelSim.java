package io.github.domanell.arcvolume;

import java.util.Random;

/** Synthetic receiver model: reported integer is floor or nearest of its half-step level. */
public final class HalfStepModelSim {
    static final class Result {
        final HalfStepTracker predictor = new HalfStepTracker(50, 0, 100);
        int receiver = 100; // half-steps
        int android = 50;
        int halfShown = 100;
        int rawShown = 100;
        int count, correctHalf, correctRaw, maxHalfError, backwards, invisible;
        long halfError, rawError;

        void press(int direction, boolean tv, boolean reportNow, boolean roundUp) {
            int next = Math.max(0, Math.min(200, receiver + direction));
            if (next == receiver) return;
            receiver = next;
            boolean observed = false;
            if (tv) {
                int local = Math.max(0, Math.min(100, android + direction));
                if (local != android) {
                    halfShown = predictor.onIndex(android, local, 4097);
                    rawShown = local * 2;
                    android = local;
                    observed = true;
                }
            }
            if (reportNow) observed = report(roundUp, direction) || observed;
            if (!observed) invisible++;
            count++;
            int halfDiff = Math.abs(halfShown - receiver);
            int rawDiff = Math.abs(rawShown - receiver);
            if (halfDiff == 0) correctHalf++;
            if (rawDiff == 0) correctRaw++;
            halfError += halfDiff;
            rawError += rawDiff;
            maxHalfError = Math.max(maxHalfError, halfDiff);
            if (halfShown < 0 || halfShown > 200) throw new AssertionError("outside bounds");
            // End of a burst: mirror the service's settle timeout when a report is due.
            if (reportNow) halfShown = predictor.settle(android);
        }
        boolean report(boolean roundUp, int direction) {
            int index = (receiver + (roundUp ? 1 : 0)) / 2;
            if (index != android) {
                int oldShown = halfShown;
                halfShown = predictor.onIndex(android, index, 256);
                rawShown = index * 2;
                android = index;
                if ((halfShown - oldShown) * direction < 0) backwards++;
                return true;
            }
            return false;
        }
        void print(String name) {
            System.out.printf(java.util.Locale.US,
                "%s presses=%d half_correct=%.1f%% raw_correct=%.1f%% half_mean_error=%.3f raw_mean_error=%.3f half_max_error=%.1f backward_corrections=%d unobserved_presses=%d%n",
                name, count, 100.0 * correctHalf / count, 100.0 * correctRaw / count,
                halfError / (2.0 * count), rawError / (2.0 * count), maxHalfError / 2.0,
                backwards, invisible);
        }
    }
    public static void main(String[] args) {
        for (boolean roundUp : new boolean[] {false, true}) {
            String rounding = roundUp ? "nearest-up" : "floor";
            Result random = new Result();
            Random rng = new Random(20261130);
            for (int i = 0; i < 10000; i++) random.press(rng.nextBoolean() ? 1 : -1, true, true, roundUp);
            random.print("random-tv-" + rounding);

            Result directed = new Result();
            for (int i = 0; i < 10000; i++) directed.press((i / 80) % 2 == 0 ? 1 : -1, true, true, roundUp);
            directed.print("long-direction-tv-" + rounding);

            Result fast = new Result();
            rng = new Random(20261130);
            for (int i = 0; i < 10000; i++) fast.press(rng.nextBoolean() ? 1 : -1, true, rng.nextInt(4) == 0, roundUp);
            fast.print("random-delayed-report-" + rounding);

            Result mixed = new Result();
            rng = new Random(20261130);
            for (int i = 0; i < 10000; i++) mixed.press(rng.nextBoolean() ? 1 : -1, rng.nextInt(4) != 0, true, roundUp);
            mixed.print("random-mixed-" + rounding);

            Result held = new Result();
            for (int i = 0; i < 10000; i++) {
                int direction = (i / 80) % 2 == 0 ? 1 : -1;
                boolean last = i % 8 == 7;
                held.press(direction, true, last, roundUp);
            }
            held.print("held-delayed-report-" + rounding);
        }
    }
}
