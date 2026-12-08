/*
 * Copyright (C) 2026 ThinkingData
 */
package cn.thinkingdata.analytics;

import android.content.Context;
import android.content.Intent;

import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.After;
import org.junit.AfterClass;
import org.junit.Before;
import org.junit.BeforeClass;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import cn.thinkingdata.analytics.aop.push.TAPushUtils;
import cn.thinkingdata.analytics.utils.plugin.TDPluginMessage;
import cn.thinkingdata.analytics.utils.plugin.TDPluginUtils;
import cn.thinkingdata.core.router.TRouter;
import cn.thinkingdata.core.router.TRouterMap;
import okhttp3.mockwebserver.MockWebServer;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/** Verifies automatic push receipts and operations events through real SDK uploads. */
@RunWith(AndroidJUnit4.class)
public class PushClickTest extends BaseSdkTest {

    private static final String APP_ID = "at_push_click_001";
    private static final String EVENT_NAME = "te_ops_push_click";
    private static final String RECEIPT_KEY = "#ops_receipt_properties";
    private static final String BOUNDARY_EVENT = "push_click_test_boundary";

    private static Context context;
    private static MockWebServer server;
    private static ThinkingAnalyticsSDK sdk;
    private static List<TDPluginMessage> messages;
    private static List<TDPluginMessage> savedMessages;
    private static Map<Context, Map<String, ThinkingAnalyticsSDK>> instances;
    private static Map<Context, Map<String, ThinkingAnalyticsSDK>> savedInstances;

    @BeforeClass
    @SuppressWarnings("unchecked")
    public static void classSetUp() throws Exception {
        // Plugin delivery visits all instances and caches messages for later initialization.
        // Isolate both collections so other test classes do not receive or replay our events.
        Field messagesField = TDPluginUtils.class.getDeclaredField("tdMsgList");
        messagesField.setAccessible(true);
        messages = (List<TDPluginMessage>) messagesField.get(null);
        savedMessages = new ArrayList<>(messages);
        messages.clear();
        Field instancesField = ThinkingAnalyticsSDK.class.getDeclaredField("sInstanceMap");
        instancesField.setAccessible(true);
        instances = (Map<Context, Map<String, ThinkingAnalyticsSDK>>) instancesField.get(null);
        synchronized (instances) {
            savedInstances = new HashMap<>(instances);
            instances.clear();
        }

        context = ApplicationProvider.getApplicationContext();
        server = new MockWebServer();
        server.start();
        sdk = initSdk(context, APP_ID, server);
    }

    @AfterClass
    public static void classTearDown() throws Exception {
        try {
            if (sdk != null) sdk.mConfig.mEnableAutoPush = false;
            if (server != null) server.shutdown();
        } finally {
            if (messages != null && savedMessages != null) {
                messages.clear();
                messages.addAll(savedMessages);
            }
            if (instances != null && savedInstances != null) {
                synchronized (instances) {
                    instances.clear();
                    instances.putAll(savedInstances);
                }
            }
        }
    }

    @Before
    public void setUp() throws Exception {
        messages.clear();
        sdk.mConfig.mEnableAutoPush = true;
        prepareBetweenTests(context, APP_ID, server, sdk, 10);
        // Hold plugin-triggered flushes until the boundary event has also been persisted.
        sdk.setTrackStatus(ThinkingAnalyticsSDK.TATrackStatus.SAVE_ONLY);
        waitForTrackTasks();
    }

    @After
    public void tearDown() throws Exception {
        try {
            sdk.mConfig.mEnableAutoPush = false;
            cleanupAfterTest(server);
        } finally {
            messages.clear();
        }
    }

    @Test
    public void objectReceipt_uploadsInsideEnvelopeWithPresetPropertiesOutside() throws Exception {
        JSONObject receipt = receipt();
        Intent intent = intentWithReceipt(receipt);

        assertTrue(TAPushUtils.handleBundleExtraData(intent));

        JSONArray events = uploadEvents();
        assertEquals(2, events.length());
        JSONObject properties = events.getJSONObject(0).getJSONObject("properties");
        assertEquals(EVENT_NAME, events.getJSONObject(0).getString("#event_name"));
        assertEquals("Android", properties.getString("#lib"));
        assertReceipt(receipt, properties);
        assertFalse(properties.getJSONObject(RECEIPT_KEY).has("#lib"));
    }

    @Test
    public void stringReceipt_uploadsInsideEnvelope() throws Exception {
        JSONObject receipt = receipt();

        assertTrue(TAPushUtils.handleIntentExtraData(intentWithReceipt(receipt.toString())));

        JSONArray events = uploadEvents();
        assertEquals(2, events.length());
        assertReceipt(receipt, events.getJSONObject(0).getJSONObject("properties"));
    }

    @Test
    public void startIntent_stopsAfterFirstSuccessfulParser() throws Exception {
        TAPushUtils.handleStartIntent(intentWithReceipt(receipt()));

        JSONArray events = uploadEvents();
        assertEquals("The same te_extras must not be handled by both Bundle and Intent parsers",
                2, events.length());
        assertEquals(EVENT_NAME, events.getJSONObject(0).getString("#event_name"));
    }

    @Test
    public void invalidReceipt_doesNotUploadAnEmptyClickEvent() throws Exception {
        String[] inputs = {null, "", "{", "{}", "{\"#ops_receipt_properties\":null}",
                "{\"#ops_receipt_properties\":1}", "{\"#ops_receipt_properties\":[]}",
                "{\"#ops_receipt_properties\":\"not-json\"}"};
        for (String input : inputs) {
            assertFalse(TAPushUtils.trackPushClickEvent(input));
        }

        assertEquals(1, uploadEvents().length());
    }

    @Test
    public void autoPushDisabled_doesNotUploadAnAutomaticClick() throws Exception {
        sdk.mConfig.mEnableAutoPush = false;

        assertTrue(TAPushUtils.handleBundleExtraData(intentWithReceipt(receipt())));

        assertEquals(1, uploadEvents().length());
    }

    @Test
    public void operationsPlugin_preservesEventNameAndPropertiesWhenAutoPushIsDisabled()
            throws Exception {
        sdk.mConfig.mEnableAutoPush = false;
        JSONObject pushProperties = new JSONObject().put(RECEIPT_KEY, receipt())
                .put("campaign_name", "welcome_campaign");
        sendOperationsEvent(2, EVENT_NAME, pushProperties);
        JSONObject strategyProperties = new JSONObject().put("#ops_task_id", "0082")
                .put("#ops_push_status", 6);
        sendOperationsEvent(4, "te_ops_client_trigger_record", strategyProperties);

        JSONArray events = uploadEvents();
        assertEquals(3, events.length());
        JSONObject pushEvent = events.getJSONObject(0);
        assertEquals(EVENT_NAME, pushEvent.getString("#event_name"));
        JSONObject uploadedPush = pushEvent.getJSONObject("properties");
        assertEquals("welcome_campaign", uploadedPush.getString("campaign_name"));
        assertReceipt(receipt(), uploadedPush);
        assertFalse(uploadedPush.getJSONObject(RECEIPT_KEY).has(RECEIPT_KEY));
        JSONObject strategyEvent = events.getJSONObject(1);
        assertEquals("te_ops_client_trigger_record", strategyEvent.getString("#event_name"));
        JSONObject uploadedStrategy = strategyEvent.getJSONObject("properties");
        assertEquals("0082", uploadedStrategy.getString("#ops_task_id"));
        assertEquals(6, uploadedStrategy.getInt("#ops_push_status"));
        assertFalse(uploadedStrategy.has(RECEIPT_KEY));
    }

    private static JSONArray uploadEvents() throws Exception {
        trackAndWait(sdk, BOUNDARY_EVENT, null);
        sdk.setTrackStatus(ThinkingAnalyticsSDK.TATrackStatus.NORMAL);
        JSONArray events = decodeRequestBody(flushAndAssertRequest(sdk, server));
        assertEquals(BOUNDARY_EVENT,
                events.getJSONObject(events.length() - 1).getString("#event_name"));
        return events;
    }

    private static Intent intentWithReceipt(Object receipt) throws Exception {
        String extras = new JSONObject().put(RECEIPT_KEY, receipt)
                .put("ops_loading_type", "OPEN_APP").toString();
        return new Intent().putExtra("te_extras", extras);
    }

    private static void sendOperationsEvent(int from, String eventName, JSONObject properties) {
        TRouter.getInstance().build(TRouterMap.ANALYTIC_ROUTE_PATH)
                .withAction("track")
                .withObject("appId", APP_ID)
                .withObject("from", from)
                .withObject("eventName", eventName)
                .withObject("properties", properties)
                .withObject("trackDebugType", 0)
                .navigation();
    }

    private static void assertReceipt(JSONObject receipt, JSONObject properties) throws Exception {
        JSONObject uploaded = properties.getJSONObject(RECEIPT_KEY);
        assertEquals(receipt.length(), uploaded.length());
        java.util.Iterator<String> keys = receipt.keys();
        while (keys.hasNext()) {
            String key = keys.next();
            assertEquals(receipt.get(key), uploaded.get(key));
            assertFalse("Receipt fields must not leak into event properties", properties.has(key));
        }
    }

    private static JSONObject receipt() throws Exception {
        return new JSONObject().put("ops_project_id", 1)
                .put("ops_task_id", "0082")
                .put("ops_task_instance_id", "0082_20261126")
                .put("ops_push_language", "default")
                .put("ops_task_exec_detail_id", "55");
    }
}
