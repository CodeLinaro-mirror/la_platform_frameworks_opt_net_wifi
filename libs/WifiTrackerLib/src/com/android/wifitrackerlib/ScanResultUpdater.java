/*
 * Copyright (C) 2019 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.android.wifitrackerlib;

import android.net.wifi.ScanResult;
import android.util.ArrayMap;
import android.util.Pair;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * In-memory cache to keep a running list of scan results merged by SSID+BSSID pair.
 *
 * Thread-safe.
 */
public class ScanResultUpdater {
    private static final long DEFAULT_SCAN_INTERVAL_MILLIS = 10_000;

    /** Container tracking a ScanResult and the generation count when it was last seen. */
    private static class ScanResultEntry {
        final ScanResult mScanResult;
        int mLastSeenScanGeneration;

        ScanResultEntry(@NonNull ScanResult scanResult, int scanGeneration) {
            mScanResult = scanResult;
            mLastSeenScanGeneration = scanGeneration;
        }
    }

    private final Map<Pair<String, String>, ScanResultEntry> mScanResultsBySsidAndBssid =
            new ArrayMap<>();
    private final int mMaxScanGenerations;
    private int mCurrentScanGeneration = 0;
    private final Object mLock = new Object();

    /**
     * Creates a ScanResultUpdater with a max scan age in milliseconds.
     */
    public ScanResultUpdater(long maxScanAgeMillis) {
        this(maxScanAgeMillis, DEFAULT_SCAN_INTERVAL_MILLIS);
    }

    /**
     * Creates a ScanResultUpdater with a max scan age and scan interval in milliseconds.
     * The number of scan generations to keep is computed from the ratio of maxScanAgeMillis to
     * scanIntervalMillis.
     */
    public ScanResultUpdater(long maxScanAgeMillis, long scanIntervalMillis) {
        mMaxScanGenerations = Math.max(1,
                (int) Math.ceil((double) maxScanAgeMillis / Math.max(1, scanIntervalMillis)));
    }

    /**
     * Updates the scan result cache with newly available scan results from a successful scan.
     * The scan generation is advanced and entries not seen in the last N generations are evicted.
     * An empty list indicates a successful scan where 0 access points were found.
     */
    public void update(@Nullable List<ScanResult> newResults) {
        if (newResults == null) {
            newResults = Collections.emptyList();
        }
        synchronized (mLock) {
            mCurrentScanGeneration++;
            for (ScanResult result : newResults) {
                final Pair<String, String> key = new Pair<>(result.SSID, result.BSSID);
                ScanResultEntry prevEntry = mScanResultsBySsidAndBssid.get(key);
                if (prevEntry == null || (prevEntry.mScanResult.timestamp < result.timestamp)) {
                    mScanResultsBySsidAndBssid.put(key,
                            new ScanResultEntry(result, mCurrentScanGeneration));
                } else {
                    prevEntry.mLastSeenScanGeneration = mCurrentScanGeneration;
                }
            }
            // Evict entries not seen in the last N scan generations
            mScanResultsBySsidAndBssid.entrySet().removeIf(entry ->
                    mCurrentScanGeneration - entry.getValue().mLastSeenScanGeneration
                            >= mMaxScanGenerations);
        }
    }

    /**
     * Returns the current up-to-date scan results merged by SSID+BSSID pair.
     */
    @NonNull
    public List<ScanResult> getScanResults() {
        synchronized (mLock) {
            List<ScanResult> results = new ArrayList<>(mScanResultsBySsidAndBssid.size());
            for (ScanResultEntry entry : mScanResultsBySsidAndBssid.values()) {
                results.add(entry.mScanResult);
            }
            return results;
        }
    }
}
