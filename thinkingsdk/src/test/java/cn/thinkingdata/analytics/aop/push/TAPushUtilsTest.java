/*
 * Copyright (C) 2026 ThinkingData
 */
package cn.thinkingdata.analytics.aop.push;

import android.content.Context;

import org.json.JSONObject;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import cn.thinkingdata.analytics.ThinkingAnalyticsSDK;
import cn.thinkingdata.analytics.utils.TDConstants;
import cn.thinkingdata.analytics.utils.plugin.TDPluginMessage;
import cn.thinkingdata.analytics.utils.plugin.TDPluginUtils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/** Tests the real push parser and queued messages without Android SDK initialization. */
public class TAPushUtilsTest {

    private static final String RECEIPT_KEY = "#ops_receipt_properties";

    private List<TDPluginMessage> messages;
    private List<TDPluginMessage> savedMessages;
    private Map<Context, Map<String, ThinkingAnalyticsSDK>> instances;
    private Map<Context, Map<String, ThinkingAnalyticsSDK>> savedInstances;

    @Before
    @SuppressWarnings("unchecked")
    public void setUp() throws Exception {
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
    }

    @After
    public void tearDown() {
        messages.clear();
        messages.addAll(savedMessages);
        synchronized (instances) {
            instances.clear();
            instances.putAll(savedInstances);
        }
    }

    @Test
    public void objectReceipt_isWrappedWithoutOtherPushExtras() throws Exception {
        JSONObject receipt = receipt();
        JSONObject extras = new JSONObject()
                .put(RECEIPT_KEY, receipt)
                .put("ops_loading_type", "OPEN_APP")
                .put("passthrough_params", new JSONObject().put("product_id", "SKU-001"));

        TAPushUtils.trackPushClickEvent(extras.toString());

        assertWrappedReceipt(receipt);
    }

    @Test
    public void objectReceipt_returnsTrueWhenQueuedBeforeSdkInitialization() throws Exception {
        assertTrue(TAPushUtils.trackPushClickEvent(
                new JSONObject().put(RECEIPT_KEY, receipt()).toString()));
        assertEquals(1, messages.size());
    }

    @Test
    public void stringReceipt_isParsedWrappedAndReturnsTrue() throws Exception {
        JSONObject receipt = receipt();

        assertTrue(TAPushUtils.trackPushClickEvent(
                new JSONObject().put(RECEIPT_KEY, receipt.toString()).toString()));

        assertWrappedReceipt(receipt);
    }

    @Test
    public void emptyReceiptObject_isStillAccepted() throws Exception {
        JSONObject receipt = new JSONObject();

        assertTrue(TAPushUtils.trackPushClickEvent(
                new JSONObject().put(RECEIPT_KEY, receipt).toString()));

        assertWrappedReceipt(receipt);
    }

    @Test
    public void missingOrUnsupportedReceipt_returnsFalseWithoutQueuing() {
        String[] inputs = {"{}", "{\"#ops_receipt_properties\":null}",
                "{\"#ops_receipt_properties\":1}", "{\"#ops_receipt_properties\":true}",
                "{\"#ops_receipt_properties\":[]}"};

        for (String input : inputs) {
            assertFalse(input, TAPushUtils.trackPushClickEvent(input));
        }

        assertTrue(messages.isEmpty());
    }

    @Test
    public void malformedExtras_returnsFalseWithoutQueuing() {
        String[] inputs = {"", "{", "null", "[]"};

        for (String input : inputs) {
            assertFalse(input, TAPushUtils.trackPushClickEvent(input));
        }

        assertTrue(messages.isEmpty());
    }

    @Test
    public void malformedStringReceipt_returnsFalseWithoutQueuing() throws Exception {
        for (String receipt : new String[]{"", "not-json", "[]"}) {
            assertFalse(TAPushUtils.trackPushClickEvent(
                    new JSONObject().put(RECEIPT_KEY, receipt).toString()));
        }

        assertTrue(messages.isEmpty());
    }

    private void assertWrappedReceipt(JSONObject receipt) throws Exception {
        assertEquals(1, messages.size());
        TDPluginMessage message = messages.get(0);
        assertEquals("te_ops_push_click", message.eventName);
        assertEquals("", message.appId);
        assertEquals(TDPluginMessage.TD_FROM_ASM, message.from);
        assertEquals(TDConstants.DataType.TRACK, message.type);
        assertEquals(1, message.properties.length());
        assertEquals(receipt.toString(), message.properties.getJSONObject(RECEIPT_KEY).toString());
    }

    private static JSONObject receipt() throws Exception {
        return new JSONObject().put("ops_project_id", 1)
                .put("ops_task_id", "0082")
                .put("ops_task_instance_id", "0082_20261126")
                .put("ops_push_language", "default")
                .put("ops_task_exec_detail_id", "55");
    }
}
