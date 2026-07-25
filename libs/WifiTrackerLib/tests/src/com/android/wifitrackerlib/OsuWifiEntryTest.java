/*
 * Copyright (C) 2026 The Android Open Source Project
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

import static com.google.common.truth.Truth.assertThat;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import android.app.admin.DevicePolicyManager;
import android.app.admin.policy.DeviceConnectivityManagement.Wifi;
import android.content.Context;
import android.net.Uri;
import android.net.wifi.WifiManager;
import android.net.wifi.hotspot2.OsuProvider;
import android.os.Handler;
import android.os.UserManager;
import android.os.test.TestLooper;
import android.platform.test.flag.junit.SetFlagsRule;

import com.android.dx.mockito.inline.extended.ExtendedMockito;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.mockito.MockitoSession;
import org.mockito.quality.Strictness;

public class OsuWifiEntryTest {
    @Rule public final SetFlagsRule mSetFlagsRule = new SetFlagsRule();

    private MockitoSession mSession;
    @Mock private WifiTrackerInjector mMockInjector;
    @Mock private Context mMockContext;
    @Mock private WifiManager mMockWifiManager;
    @Mock private UserManager mMockUserManager;
    @Mock private OsuProvider mMockOsuProvider;
    @Mock private DevicePolicyManager mMockDevicePolicyManager;

    private TestLooper mTestLooper;
    private Handler mTestHandler;

    @Before
    public void setUp() {
        MockitoAnnotations.initMocks(this);
        mSession = ExtendedMockito.mockitoSession()
                .spyStatic(NonSdkApiWrapper.class)
                .strictness(Strictness.LENIENT)
                .startMocking();

        mTestLooper = new TestLooper();
        mTestHandler = new Handler(mTestLooper.getLooper());

        when(mMockInjector.getContext()).thenReturn(mMockContext);
        when(mMockInjector.getUserManager()).thenReturn(mMockUserManager);
        when(mMockInjector.getDevicePolicyManager()).thenReturn(mMockDevicePolicyManager);
        when(mMockOsuProvider.getFriendlyName()).thenReturn("friendlyName");
        when(mMockOsuProvider.getServerUri()).thenReturn(Uri.parse("https://server.uri"));
    }

    @After
    public void tearDown() {
        if (mSession != null) {
            mSession.finishMocking();
        }
    }

    @Test
    public void testHasAdminRestrictions_policyManagedOnly_unmanaged_returnsTrue() {
        ExtendedMockito.doReturn(Wifi.WIFI_NETWORK_SELECTION_MANAGED_ONLY)
                .when(() -> NonSdkApiWrapper.getWifiNetworkSelectionPolicy(any()));
        OsuWifiEntry entry = new OsuWifiEntry(mMockInjector, mTestHandler, mMockOsuProvider,
            mMockWifiManager, false /* forSavedNetworksPage */);

        entry.setAlreadyProvisioned(false);

        assertThat(entry.hasAdminRestrictions()).isTrue();
    }

    @Test
    public void testGetSummary_hasAdminRestrictions_returnsAdminRestrictedSummary() {
        ExtendedMockito.doReturn(true)
                        .when(() -> NonSdkApiWrapper.shouldShowAdminRestrictedSummary());
        String adminRestricted = "Blocked by IT policy";
        when(mMockContext.getString(R.string.wifitrackerlib_policy_restricted_network))
                .thenReturn(adminRestricted);
        OsuWifiEntry entry = ExtendedMockito.spy(new OsuWifiEntry(mMockInjector, mTestHandler,
                mMockOsuProvider, mMockWifiManager, false /* forSavedNetworksPage */));
        ExtendedMockito.doReturn(true).when(entry).hasAdminRestrictions();

        assertThat(entry.getSummary()).isEqualTo(adminRestricted);
    }

    @Test
    public void testGetSummary_hasAdminRestrictions_flagDisabled_returnsAdminRestrictedSummary() {
        ExtendedMockito.doReturn(false)
                        .when(() -> NonSdkApiWrapper.shouldShowAdminRestrictedSummary());
        String adminRestricted = "Not allowed by your organization";
        when(mMockContext.getString(R.string.wifitrackerlib_admin_restricted_network))
                .thenReturn(adminRestricted);
        OsuWifiEntry entry = ExtendedMockito.spy(new OsuWifiEntry(mMockInjector, mTestHandler,
                mMockOsuProvider, mMockWifiManager, false /* forSavedNetworksPage */));
        ExtendedMockito.doReturn(true).when(entry).hasAdminRestrictions();

        assertThat(entry.getSummary()).isEqualTo(adminRestricted);
    }

    @Test
    public void testHasAdminRestrictions_policyNoRestriction_unmanaged_returnsFalse() {
        ExtendedMockito.doReturn(Wifi.WIFI_NETWORK_SELECTION_NO_RESTRICTION)
                .when(() -> NonSdkApiWrapper.getWifiNetworkSelectionPolicy(any()));
        OsuWifiEntry entry = new OsuWifiEntry(mMockInjector, mTestHandler, mMockOsuProvider,
            mMockWifiManager, false /* forSavedNetworksPage */);

        entry.setAlreadyProvisioned(false);

        assertThat(entry.hasAdminRestrictions()).isFalse();
    }

    @Test
    public void testCanOnlyAutoConnect_returnsFalse() {
        ExtendedMockito.doReturn(Wifi.WIFI_NETWORK_SELECTION_MANAGED_WHEN_AVAILABLE)
                .when(() -> NonSdkApiWrapper.getWifiNetworkSelectionPolicy(any()));
        OsuWifiEntry entry = new OsuWifiEntry(mMockInjector, mTestHandler, mMockOsuProvider,
                mMockWifiManager, false /* forSavedNetworksPage */);

        assertThat(entry.canOnlyAutoConnect()).isFalse();
    }

    @Test
    public void testHasAdminRestrictions_policyManagedWhenAvailable_available() {
        ExtendedMockito.doReturn(Wifi.WIFI_NETWORK_SELECTION_MANAGED_WHEN_AVAILABLE)
                .when(() -> NonSdkApiWrapper.getWifiNetworkSelectionPolicy(any()));
        OsuWifiEntry entry = new OsuWifiEntry(mMockInjector, mTestHandler, mMockOsuProvider,
                mMockWifiManager, false /* forSavedNetworksPage */);

        entry.setAlreadyProvisioned(false);
        entry.setHasManagedWifiAvailable(true);

        assertThat(entry.hasAdminRestrictions()).isTrue();
    }

    @Test
    public void testHasAdminRestrictions_policyManagedWhenAvailable_notAvailable() {
        ExtendedMockito.doReturn(Wifi.WIFI_NETWORK_SELECTION_MANAGED_WHEN_AVAILABLE)
                .when(() -> NonSdkApiWrapper.getWifiNetworkSelectionPolicy(any()));
        OsuWifiEntry entry = new OsuWifiEntry(mMockInjector, mTestHandler, mMockOsuProvider,
                mMockWifiManager, false /* forSavedNetworksPage */);

        entry.setAlreadyProvisioned(false);
        entry.setHasManagedWifiAvailable(false);

        assertThat(entry.hasAdminRestrictions()).isFalse();
    }
}
