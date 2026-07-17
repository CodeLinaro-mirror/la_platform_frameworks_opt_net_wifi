/*
 * Copyright (C) 2021 The Android Open Source Project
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

import android.app.admin.DevicePolicyManager;
import android.content.Context;
import android.content.res.Resources;
import android.net.ConnectivityManager;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.UserManager;
import android.security.Flags;
import android.security.advancedprotection.AdvancedProtectionFeature;
import android.security.advancedprotection.AdvancedProtectionManager;
import android.util.ArraySet;
import android.util.Log;

import androidx.annotation.AnyThread;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.time.Clock;
import java.util.List;
import java.util.Set;

/**
 * Wrapper class for commonly referenced objects and static data.
 */
public class WifiTrackerInjector {
    private static final String TAG = WifiTrackerInjector.class.getSimpleName();

    @NonNull private final Context mContext;
    @NonNull private final Clock mClock;
    private final boolean mIsDemoMode;
    @Nullable
    private final ConnectivityManager mConnectivityManager;
    private final UserManager mUserManager;
    private final DevicePolicyManager mDevicePolicyManager;
    @NonNull private final Set<String> mNoAttributionAnnotationPackages;
    private volatile int mCachedWifiState = WifiManager.WIFI_STATE_DISABLED;
    private volatile boolean mCachedWifiManagerVerboseLoggingValue = false;
    private volatile boolean mIsVerboseLoggingEnabledForUserdebug;
    private volatile boolean mIsVerboseLoggingDisabledByClient = false;
    @Nullable private final AdvancedProtectionManager mAapmManager;
    private volatile boolean mIsAapmEnabled = false;
    private volatile Boolean mIsAapmWifiFeatureEnabled = null;

    // TODO(b/201571677): Migrate the rest of the common objects to WifiTrackerInjector.
    WifiTrackerInjector(@NonNull Context context, Clock clock) {
        mContext = context;
        mClock = clock;
        mConnectivityManager = context.getSystemService(ConnectivityManager.class);
        mIsDemoMode = NonSdkApiWrapper.isDemoMode(context);
        mUserManager = context.getSystemService(UserManager.class);
        mDevicePolicyManager = context.getSystemService(DevicePolicyManager.class);
        mNoAttributionAnnotationPackages = new ArraySet<>();
        String[] noAttributionAnnotationPackages = context.getString(
                R.string.wifitrackerlib_no_attribution_annotation_packages).split(",");
        for (int i = 0; i < noAttributionAnnotationPackages.length; i++) {
            mNoAttributionAnnotationPackages.add(noAttributionAnnotationPackages[i]);
        }
        Resources res = context.getResources();
        mIsVerboseLoggingEnabledForUserdebug = res.getBoolean(
                R.bool.wifitrackerlib_enable_verbose_logging_for_userdebug)
                && Build.TYPE.equals("userdebug");

        // TODO(b/477286489): Update to Build.VERSION.SDK_INT > Build.VERSION_CODES.BAKLAVA
        if (isAtLeastB()
                && Flags.aapmFeatureDisableInsecureWifiAutojoin()) {
            mAapmManager = mContext.getSystemService(AdvancedProtectionManager.class);
            if (mAapmManager != null) {
                mIsAapmEnabled = mAapmManager.isAdvancedProtectionEnabled();
            }
        } else {
            mAapmManager = null;
        }
    }

    @NonNull public Context getContext() {
        return mContext;
    }

    /**
     * Returns the common clock used for timing operations, such as scan result timeouts and
     * "recently disconnected" status.
     */
    @NonNull public Clock getClock() {
        return mClock;
    }

    public boolean isDemoMode() {
        return mIsDemoMode;
    }

    public UserManager getUserManager() {
        return mUserManager;
    }

    public DevicePolicyManager getDevicePolicyManager() {
        return mDevicePolicyManager;
    }

    /**
     * Returns the set of package names which we should not show attribution annotations for.
     */
    @NonNull public Set<String> getNoAttributionAnnotationPackages() {
        return mNoAttributionAnnotationPackages;
    }

    /**
     * Sets the cached Wi-Fi state.
     */
    @AnyThread
    void cacheWifiState(int state) {
        mCachedWifiState = state;
    }

    /**
     * Gets the cached Wi-Fi state.
     */
    @AnyThread
    int getCachedWifiState() {
        return mCachedWifiState;
    }

    /**
     * Sets the cached value for Wi-Fi verbose logging.
     *
     * @param enabled the verbose logging status.
     */
    void cacheWifiManagerVerboseLoggingValue(boolean enabled) {
        mCachedWifiManagerVerboseLoggingValue = enabled;
    }

    /**
     * Whether verbose logging is enabled.
     */
    public boolean isVerboseLoggingEnabled() {
        return !mIsVerboseLoggingDisabledByClient
                && (mCachedWifiManagerVerboseLoggingValue || mIsVerboseLoggingEnabledForUserdebug);
    }

    /**
     * Whether verbose summaries should be shown in WifiEntry.
     */
    public boolean isVerboseSummaryEnabled() {
        return !mIsVerboseLoggingDisabledByClient && mCachedWifiManagerVerboseLoggingValue;
    }

    /**
     * Permanently disables verbose logging. Intended for status bar use.
     */
    public void setVerboseLoggingDisabledByClient() {
        mIsVerboseLoggingDisabledByClient = true;
    }

    @Nullable
    public ConnectivityManager getConnectivityManager() {
        return mConnectivityManager;
    }

    /**
     * Injection wrapper for checking the SDK level is at least Baklava.
     */
    public boolean isAtLeastB() {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.BAKLAVA;
    }

    boolean isAtLeastCinnamonBun1() {
        return Build.VERSION.SDK_INT_FULL >= Build.VERSION_CODES_FULL.CINNAMON_BUN_1;
    }

    public boolean isAapmEnabled() {
        return mIsAapmEnabled;
    }

    public void setAapmEnabled(boolean isEnabled) {
        synchronized (this) {
            mIsAapmEnabled = isEnabled;
        }
    }

    void setAapmWifiFeatureEnabled(boolean isEnabled) {
        synchronized (this) {
            mIsAapmWifiFeatureEnabled = isEnabled;
        }
    }

    /** Returns whether the AAPM Wi-Fi feature is enabled. */
    public boolean isAapmWifiFeatureEnabled() {
        if (!Flags.aapmFeatureDisableInsecureWifiAutojoinV2()) {
            return false;
        }

        Boolean result = mIsAapmWifiFeatureEnabled;
        if (result == null) {
            synchronized (this) {
                result = mIsAapmWifiFeatureEnabled;
                if (result == null) {
                    result = queryAapmWifiFeatureEnabled();
                    if (result == null) {
                        return false;
                    }
                    mIsAapmWifiFeatureEnabled = result;
                }
            }
        }
        return Boolean.TRUE.equals(result);
    }

    @Nullable
    private Boolean queryAapmWifiFeatureEnabled() {
        if (isAtLeastCinnamonBun1()
                && mAapmManager != null
                && Flags.aapmFeatureDisableInsecureWifiAutojoinV2()) {
            try {
                List<AdvancedProtectionFeature> features =
                        mAapmManager.getAdvancedProtectionFeatures(new int[] {
                            AdvancedProtectionManager
                                    .FEATURE_ID_DISALLOW_INSECURE_WIFI_AUTOJOIN
                        });
                if (features != null && !features.isEmpty() && features.get(0) != null) {
                    return features.get(0).isEnabled();
                }
            } catch (RuntimeException e) {
                Log.e(TAG, "Failed to query AAPM Wi-Fi feature enabled state", e);
                return null;
            }
        }
        return false;
    }
}
