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
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import android.content.Context;
import android.content.res.Resources;
import android.net.ConnectivityManager;
import android.os.UserManager;
import android.security.advancedprotection.AdvancedProtectionFeature;
import android.security.advancedprotection.AdvancedProtectionManager;

import com.android.dx.mockito.inline.extended.ExtendedMockito;

import java.time.Clock;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import android.platform.test.flag.junit.SetFlagsRule;
import android.security.Flags;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.mockito.MockitoSession;
import org.mockito.quality.Strictness;

public class WifiTrackerInjectorTest {

    @Mock private Context mMockContext;
    @Mock private Clock mMockClock;
    @Mock private Resources mMockResources;
    @Mock private ConnectivityManager mMockConnectivityManager;
    @Mock private UserManager mMockUserManager;
    @Mock private AdvancedProtectionManager mMockAapmManager;
    @Mock private AdvancedProtectionFeature mMockAapmFeature;

    @Rule public final SetFlagsRule mSetFlagsRule = new SetFlagsRule();

    private TestWifiTrackerInjector mTestInjector;
    private MockitoSession mSession;

    private static class TestWifiTrackerInjector extends WifiTrackerInjector {
        boolean mIsAtLeastCinnamonBun1 = true;

        TestWifiTrackerInjector(Context context, Clock clock) {
            super(context, clock);
        }

        @Override
        public boolean isAtLeastB() {
            return true;
        }

        @Override
        boolean isAtLeastCinnamonBun1() {
            return mIsAtLeastCinnamonBun1;
        }
    }

    @Before
    public void setUp() {
        MockitoAnnotations.initMocks(this);
        mSession = ExtendedMockito.mockitoSession()
                .spyStatic(NonSdkApiWrapper.class)
                .strictness(Strictness.LENIENT)
                .startMocking();

        mSetFlagsRule.enableFlags(
                Flags.FLAG_AAPM_FEATURE_DISABLE_INSECURE_WIFI_AUTOJOIN,
                Flags.FLAG_AAPM_FEATURE_DISABLE_INSECURE_WIFI_AUTOJOIN_V2);

        ExtendedMockito.doReturn(false).when(() -> NonSdkApiWrapper.isDemoMode(any()));

        when(mMockContext.getSystemService(ConnectivityManager.class))
                .thenReturn(mMockConnectivityManager);
        when(mMockContext.getSystemService(UserManager.class)).thenReturn(mMockUserManager);
        when(mMockContext.getSystemService(AdvancedProtectionManager.class))
                .thenReturn(mMockAapmManager);
        when(mMockContext.getString(R.string.wifitrackerlib_no_attribution_annotation_packages))
                .thenReturn("");
        when(mMockContext.getResources()).thenReturn(mMockResources);
        when(mMockResources.getBoolean(
                R.bool.wifitrackerlib_enable_verbose_logging_for_userdebug))
                .thenReturn(false);
    }

    @After
    public void cleanUp() throws Exception {
        ExtendedMockito.validateMockitoUsage();
        if (mSession != null) {
            mSession.finishMocking();
        }
    }

    @Test
    public void testIsAapmWifiFeatureEnabled_aapmManagerNull_returnsFalse() {
        when(mMockContext.getSystemService(AdvancedProtectionManager.class)).thenReturn(null);
        mTestInjector = new TestWifiTrackerInjector(mMockContext, mMockClock);

        assertThat(mTestInjector.isAapmWifiFeatureEnabled()).isFalse();
    }

    @Test
    public void testIsAapmWifiFeatureEnabled_flagAutojoinV2Disabled_returnsFalse() {
        mSetFlagsRule.disableFlags(Flags.FLAG_AAPM_FEATURE_DISABLE_INSECURE_WIFI_AUTOJOIN_V2);
        mTestInjector = new TestWifiTrackerInjector(mMockContext, mMockClock);

        assertThat(mTestInjector.isAapmWifiFeatureEnabled()).isFalse();
    }

    @Test
    public void testIsAapmWifiFeatureEnabled_sdkNotCinnamonBun1_returnsFalse() {
        mTestInjector = new TestWifiTrackerInjector(mMockContext, mMockClock);
        mTestInjector.mIsAtLeastCinnamonBun1 = false;

        assertThat(mTestInjector.isAapmWifiFeatureEnabled()).isFalse();
    }

    @Test
    public void testIsAapmWifiFeatureEnabled_featuresListNull_returnsFalse() {
        mTestInjector = new TestWifiTrackerInjector(mMockContext, mMockClock);
        when(mMockAapmManager.getAdvancedProtectionFeatures(any())).thenReturn(null);

        assertThat(mTestInjector.isAapmWifiFeatureEnabled()).isFalse();
    }

    @Test
    public void testIsAapmWifiFeatureEnabled_featuresListEmpty_returnsFalse() {
        mTestInjector = new TestWifiTrackerInjector(mMockContext, mMockClock);
        when(mMockAapmManager.getAdvancedProtectionFeatures(any())).thenReturn(new ArrayList<>());

        assertThat(mTestInjector.isAapmWifiFeatureEnabled()).isFalse();
    }

    @Test
    public void testIsAapmWifiFeatureEnabled_featureNotEnabled_returnsFalse() {
        mTestInjector = new TestWifiTrackerInjector(mMockContext, mMockClock);
        List<AdvancedProtectionFeature> features = new ArrayList<>();
        features.add(mMockAapmFeature);
        when(mMockAapmFeature.isEnabled()).thenReturn(false);
        when(mMockAapmManager.getAdvancedProtectionFeatures(any())).thenReturn(features);

        assertThat(mTestInjector.isAapmWifiFeatureEnabled()).isFalse();
    }

    @Test
    public void testIsAapmWifiFeatureEnabled_featureIsEnabled_returnsTrue() {
        mTestInjector = new TestWifiTrackerInjector(mMockContext, mMockClock);
        List<AdvancedProtectionFeature> features = Collections.singletonList(mMockAapmFeature);
        when(mMockAapmFeature.isEnabled()).thenReturn(true);
        when(mMockAapmManager.getAdvancedProtectionFeatures(any())).thenReturn(features);

        assertThat(mTestInjector.isAapmWifiFeatureEnabled()).isTrue();
    }

    @Test
    public void testIsAapmWifiFeatureEnabled_throwsThenSucceeds_doesNotCacheException() {
        mTestInjector = new TestWifiTrackerInjector(mMockContext, mMockClock);
        List<AdvancedProtectionFeature> features = Collections.singletonList(mMockAapmFeature);
        when(mMockAapmFeature.isEnabled()).thenReturn(true);

        // First call throws exception
        when(mMockAapmManager.getAdvancedProtectionFeatures(any()))
                .thenThrow(new SecurityException("Failed to query"));
        assertThat(mTestInjector.isAapmWifiFeatureEnabled()).isFalse();

        // Second call succeeds
        doReturn(features).when(mMockAapmManager).getAdvancedProtectionFeatures(any());
        assertThat(mTestInjector.isAapmWifiFeatureEnabled()).isTrue();

        // Verify it was queried twice
        verify(mMockAapmManager, org.mockito.Mockito.times(2))
                .getAdvancedProtectionFeatures(any());
    }

    @Test
    public void testIsAapmWifiFeatureEnabled_cachesResult() {
        mTestInjector = new TestWifiTrackerInjector(mMockContext, mMockClock);
        List<AdvancedProtectionFeature> features = Collections.singletonList(mMockAapmFeature);
        when(mMockAapmFeature.isEnabled()).thenReturn(true);
        when(mMockAapmManager.getAdvancedProtectionFeatures(any())).thenReturn(features);

        // Call twice
        assertThat(mTestInjector.isAapmWifiFeatureEnabled()).isTrue();
        assertThat(mTestInjector.isAapmWifiFeatureEnabled()).isTrue();

        // Verify it was only queried once
        verify(mMockAapmManager, org.mockito.Mockito.times(1))
                .getAdvancedProtectionFeatures(any());
    }

    @Test
    public void testSetAapmWifiFeatureEnabled_updatesCache() {
        mTestInjector = new TestWifiTrackerInjector(mMockContext, mMockClock);

        // Initially query returns false because AdvancedProtectionManager query has features empty
        assertThat(mTestInjector.isAapmWifiFeatureEnabled()).isFalse();

        // Update cache to true via setAapmWifiFeatureEnabled
        mTestInjector.setAapmWifiFeatureEnabled(true);

        // Should now return true (cached value)
        assertThat(mTestInjector.isAapmWifiFeatureEnabled()).isTrue();

        // Update cache to false
        mTestInjector.setAapmWifiFeatureEnabled(false);

        // Should return false (cached value)
        assertThat(mTestInjector.isAapmWifiFeatureEnabled()).isFalse();
    }
}
