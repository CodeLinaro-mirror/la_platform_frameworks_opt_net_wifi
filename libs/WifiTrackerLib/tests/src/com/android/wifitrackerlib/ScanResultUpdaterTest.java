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

import static com.android.wifitrackerlib.TestUtils.buildScanResult;

import static com.google.common.truth.Truth.assertThat;

import android.net.wifi.ScanResult;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

public class ScanResultUpdaterTest {
    private static final String SSID = "ssid";
    private static final String BSSID_1 = "11:11:11:11:11:11";
    private static final String BSSID_2 = "22:22:22:22:22:22";
    private static final long TEST_START_TIME_MS = 123_456_789;
    private static final long TEST_MAX_SCAN_AGE_MS = 15_000;

    /**
     * Verify that scan results of the same BSSID are merged to latest one.
     */
    @Test
    public void testUpdate_sameSsidBssidUpdatedMultipleTimes_latestScanReturned() {
        ScanResult oldScan = buildScanResult(SSID, BSSID_1, TEST_START_TIME_MS);
        ScanResult newScan = buildScanResult(SSID, BSSID_1, TEST_START_TIME_MS + 10);

        // Add initial scan result. List should have 1 scan.
        ScanResultUpdater updater = new ScanResultUpdater(TEST_MAX_SCAN_AGE_MS);
        updater.update(Arrays.asList(oldScan));
        assertThat(updater.getScanResults()).containsExactly(oldScan);

        // Add new scan result. Old scan result should be replaced.
        updater.update(Arrays.asList(newScan));
        assertThat(updater.getScanResults()).containsExactly(newScan);

        // Add old scan result back. New scan result should still remain.
        updater.update(Arrays.asList(oldScan));
        assertThat(updater.getScanResults()).containsExactly(newScan);
    }

    /**
     * Verify that scan results are filtered out by generational age.
     */
    @Test
    public void testUpdate_filtersOldScans() {
        ScanResultUpdater updater = new ScanResultUpdater(TEST_MAX_SCAN_AGE_MS);

        // Scan 1 (Gen 1): Add both scan results.
        ScanResult olderScan = buildScanResult(SSID, BSSID_1, TEST_START_TIME_MS);
        ScanResult newerScan = buildScanResult(SSID, BSSID_2, TEST_START_TIME_MS);
        updater.update(Arrays.asList(olderScan, newerScan));
        assertThat(updater.getScanResults()).containsExactly(olderScan, newerScan);

        // Scan 2 (Gen 2): Only newerScan is present. olderScan is kept (1 generation old).
        updater.update(Arrays.asList(newerScan));
        assertThat(updater.getScanResults()).containsExactly(olderScan, newerScan);

        // Scan 3 (Gen 3): Only newerScan is present. olderScan is evicted (2 generations old).
        updater.update(Arrays.asList(newerScan));
        assertThat(updater.getScanResults()).containsExactly(newerScan);

        // Scan 4 & 5 (Gen 4 & 5): Empty scans. newerScan is kept at Gen 4 (1 gen old),
        // then evicted at Gen 5 (2 gen old).
        updater.update(Collections.emptyList());
        assertThat(updater.getScanResults()).containsExactly(newerScan);
        updater.update(Collections.emptyList());
        assertThat(updater.getScanResults()).isEmpty();
    }

    /**
     * Verify that custom maxScanAgeMillis and scanIntervalMillis correctly configure
     * the number of scan generations to keep.
     */
    @Test
    public void testConstructor_customMaxScanAgeAndInterval_calculatesCorrectGenerations() {
        // 30s max age / 10s scan interval = 3 generations
        ScanResultUpdater updater = new ScanResultUpdater(30_000, 10_000);

        ScanResult scan1 = buildScanResult(SSID, BSSID_1, TEST_START_TIME_MS);
        ScanResult scan2 = buildScanResult(SSID, BSSID_2, TEST_START_TIME_MS);

        // Gen 1: both present
        updater.update(Arrays.asList(scan1, scan2));
        assertThat(updater.getScanResults()).containsExactly(scan1, scan2);

        // Gen 2: scan1 missed (1 gen old), kept
        updater.update(Arrays.asList(scan2));
        assertThat(updater.getScanResults()).containsExactly(scan1, scan2);

        // Gen 3: scan1 missed (2 gen old), kept
        updater.update(Arrays.asList(scan2));
        assertThat(updater.getScanResults()).containsExactly(scan1, scan2);

        // Gen 4: scan1 missed (3 gen old), evicted
        updater.update(Arrays.asList(scan2));
        assertThat(updater.getScanResults()).containsExactly(scan2);
    }

    /**
     * Verify that empty scan results from a successful scan advance the generation and
     * evict old scans after maxScanGenerations.
     */
    @Test
    public void testUpdate_emptyScanResults_advancesGenerationAndEvictsOldScans() {
        // 20s max age / 10s interval = 2 generations
        ScanResultUpdater updater = new ScanResultUpdater(20_000, 10_000);

        ScanResult scan = buildScanResult(SSID, BSSID_1, TEST_START_TIME_MS);
        // Gen 1: scan added
        updater.update(Arrays.asList(scan));
        assertThat(updater.getScanResults()).containsExactly(scan);

        // Gen 2: successful scan with 0 results -> scan kept (1 gen old)
        updater.update(Collections.emptyList());
        assertThat(updater.getScanResults()).containsExactly(scan);

        // Gen 3: successful scan with 0 results -> scan evicted (2 gen old)
        updater.update(Collections.emptyList());
        assertThat(updater.getScanResults()).isEmpty();
    }

    /**
     * Verify that an AP reported with an identical hardware timestamp across consecutive scans
     * has its generation updated and is not evicted.
     */
    @Test
    public void testUpdate_sameTimestampAcrossScans_generationUpdatedAndNotEvicted() {
        // 20s max age / 10s interval = 2 generations
        ScanResultUpdater updater = new ScanResultUpdater(20_000, 10_000);

        ScanResult scan = buildScanResult(SSID, BSSID_1, TEST_START_TIME_MS);
        ScanResult otherScan = buildScanResult(SSID, BSSID_2, TEST_START_TIME_MS);

        // Gen 1: both scans present
        updater.update(Arrays.asList(scan, otherScan));
        assertThat(updater.getScanResults()).containsExactly(scan, otherScan);

        // Gen 2: scan is present with same timestamp, otherScan has updated timestamp
        ScanResult otherScanGen2 = buildScanResult(SSID, BSSID_2, TEST_START_TIME_MS + 10_000);
        updater.update(Arrays.asList(scan, otherScanGen2));
        assertThat(updater.getScanResults()).containsExactly(scan, otherScanGen2);

        // Gen 3: scan is present with same timestamp, otherScan has updated timestamp
        ScanResult otherScanGen3 = buildScanResult(SSID, BSSID_2, TEST_START_TIME_MS + 20_000);
        updater.update(Arrays.asList(scan, otherScanGen3));
        // scan should still be present because it was seen in Gen 3
        assertThat(updater.getScanResults()).containsExactly(scan, otherScanGen3);
    }
}
