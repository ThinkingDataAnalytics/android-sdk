/*
 * Copyright (C) 2022 ThinkingData
 */
package cn.thinkingdata.analytics;

import android.app.BroadcastOptions;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.content.pm.PermissionInfo;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;

import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.filters.SdkSuppress;

import cn.thinkingdata.analytics.utils.broadcast.TDReceiver;
import okhttp3.mockwebserver.MockWebServer;
import org.junit.Test;
import org.junit.runner.RunWith;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

@RunWith(AndroidJUnit4.class)
public class TDReceiverPermissionTest extends BaseSdkTest {
    private static final String APP_ID = "at_receiver_permission";
    private static final String PERMISSION_SUFFIX = ".thinkingdata.receiver.permission";

    @Test
    @SuppressWarnings("deprecation")
    public void hostDeclaresAndRequestsSignaturePermission() throws Exception {
        Context context = ApplicationProvider.getApplicationContext();
        String packageName = context.getPackageName();
        String permission = packageName + PERMISSION_SUFFIX;
        PackageManager packageManager = context.getPackageManager();
        PermissionInfo info = packageManager.getPermissionInfo(permission, 0);

        assertEquals(packageName, info.packageName);
        assertEquals(PermissionInfo.PROTECTION_SIGNATURE, info.protectionLevel);
        assertEquals(PackageManager.PERMISSION_GRANTED,
                packageManager.checkPermission(permission, packageName));
    }

    @Test
    public void receiverAndSubprocessSenderRestrictBroadcastToHost() throws Exception {
        Context appContext = ApplicationProvider.getApplicationContext();
        RecordingContext broadcasts = new RecordingContext(appContext);
        String hostPermission = appContext.getPackageName() + PERMISSION_SUFFIX;

        TDReceiver.registerReceiver(broadcasts);

        assertEquals(hostPermission, broadcasts.senderPermission);
        int expectedFlags = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                ? Context.RECEIVER_NOT_EXPORTED : 0;
        assertEquals(expectedFlags, broadcasts.receiverFlags);

        try (MockWebServer server = new MockWebServer()) {
            server.start();
            enqueueResponses(server, 1);
            TDConfig config = TDConfig.getInstance(appContext, APP_ID, server.url("/").toString());
            config.disableRConfig = true;
            SubprocessThinkingAnalyticsSDK sender = new SubprocessThinkingAnalyticsSDK(config);
            sender.mContext = broadcasts;
            sender.login("test_account");

            assertNotNull(broadcasts.sentIntent);
            assertEquals(appContext.getPackageName(), broadcasts.sentIntent.getPackage());
            assertEquals(hostPermission, broadcasts.receiverPermission);
            assertTrue(broadcasts.filter.hasAction(broadcasts.sentIntent.getAction()));
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                assertNotNull(broadcasts.options);
                assertTrue(BroadcastOptions.fromBundle(broadcasts.options).isShareIdentityEnabled());
            }
            waitForTrackTasks();
        }
    }

    @Test
    @SdkSuppress(maxSdkVersion = Build.VERSION_CODES.S_V2)
    public void legacyReceiverDoesNotRegisterWithoutHostSignaturePermission() {
        Context host = ApplicationProvider.getApplicationContext();
        RecordingContext withoutPermission = new RecordingContext(host) {
            @Override
            public String getPackageName() {
                return host.getPackageName() + ".missing_permission_fixture";
            }
        };
        String permission = withoutPermission.getPackageName() + PERMISSION_SUFFIX;
        assertEquals(PackageManager.PERMISSION_DENIED,
                host.getPackageManager().checkPermission(permission, host.getPackageName()));

        TDReceiver.registerReceiver(withoutPermission);

        assertNull(withoutPermission.filter);
    }

    @Test
    @SdkSuppress(minSdkVersion = Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
    public void receiverWithUnavailableSenderUidRejectsBeforeReadingPayload() {
        Context host = ApplicationProvider.getApplicationContext();
        Intent unreadable = new Intent() {
            @Override
            public int getIntExtra(String name, int defaultValue) {
                throw new AssertionError("Receiver accessed extras without an authenticated sender");
            }
        };

        // An unattached receiver has no sender identity from Android.
        new TDReceiver().onReceive(host, unreadable);
    }

    private static class RecordingContext extends ContextWrapper {
        IntentFilter filter;
        String senderPermission;
        int receiverFlags;
        Intent sentIntent;
        String receiverPermission;
        Bundle options;

        RecordingContext(Context base) {
            super(base);
        }

        @Override
        public Intent registerReceiver(BroadcastReceiver receiver, IntentFilter filter) {
            return registerReceiver(receiver, filter, null, null, 0);
        }

        @Override
        public Intent registerReceiver(BroadcastReceiver receiver, IntentFilter filter, int flags) {
            return registerReceiver(receiver, filter, null, null, flags);
        }

        @Override
        public Intent registerReceiver(BroadcastReceiver receiver, IntentFilter filter,
                                       String permission, Handler scheduler) {
            return registerReceiver(receiver, filter, permission, scheduler, 0);
        }

        @Override
        public Intent registerReceiver(BroadcastReceiver receiver, IntentFilter filter,
                                       String permission, Handler scheduler, int flags) {
            this.filter = filter;
            senderPermission = permission;
            receiverFlags = flags;
            return null;
        }

        @Override
        public void sendBroadcast(Intent intent) {
            sendBroadcast(intent, null, null);
        }

        @Override
        public void sendBroadcast(Intent intent, String permission) {
            sendBroadcast(intent, permission, null);
        }

        @Override
        public void sendBroadcast(Intent intent, String permission, Bundle options) {
            sentIntent = intent;
            receiverPermission = permission;
            this.options = options;
        }
    }
}
