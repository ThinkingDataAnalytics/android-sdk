/*
 * Copyright (C) 2022 ThinkingData
 */
package cn.thinkingdata.analytics.utils.broadcast;

import android.content.Context;
import android.content.pm.PackageManager;
import android.content.pm.PermissionInfo;
import android.os.Process;

import org.junit.Before;
import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

public class TDReceiverTest {
    private static final String HOST_PACKAGE = "com.example.host";
    private static final String PERMISSION = HOST_PACKAGE + ".thinkingdata.receiver.permission";
    private final Context context = mock(Context.class);
    private final PackageManager packageManager = mock(PackageManager.class);

    @Before
    public void setUp() {
        when(context.getPackageName()).thenReturn(HOST_PACKAGE);
        when(context.getPackageManager()).thenReturn(packageManager);
    }

    @Test
    public void legacyReceiverSkipsRegistrationWhenPermissionIsMissing() throws Exception {
        when(packageManager.getPermissionInfo(PERMISSION, 0))
                .thenThrow(new PackageManager.NameNotFoundException());

        assertRegistrationSkipped();
    }

    @Test
    public void legacyReceiverSkipsRegistrationWhenPermissionHasDifferentOwner() throws Exception {
        PermissionInfo info = new PermissionInfo();
        info.packageName = "com.example.unrelated";
        info.protectionLevel = PermissionInfo.PROTECTION_SIGNATURE;
        when(packageManager.getPermissionInfo(PERMISSION, 0)).thenReturn(info);

        assertRegistrationSkipped();
    }

    @Test
    public void legacyReceiverSkipsRegistrationWhenPermissionIsNotSignatureLevel() throws Exception {
        PermissionInfo info = new PermissionInfo();
        info.packageName = HOST_PACKAGE;
        info.protectionLevel = PermissionInfo.PROTECTION_NORMAL;
        when(packageManager.getPermissionInfo(PERMISSION, 0)).thenReturn(info);

        assertRegistrationSkipped();
    }

    @Test
    public void receiverAcceptsItsOwnUidAndRejectsOtherOrUnavailableUids() {
        int hostUid = 10_001;

        assertTrue(TDReceiver.isExpectedSenderUid(hostUid, hostUid));
        assertFalse(TDReceiver.isExpectedSenderUid(10_002, hostUid));
        assertFalse(TDReceiver.isExpectedSenderUid(Process.INVALID_UID, hostUid));
    }

    private void assertRegistrationSkipped() {
        TDReceiver.registerReceiver(context);

        verify(context).getPackageName();
        verify(context).getPackageManager();
        verifyNoMoreInteractions(context);
    }
}
