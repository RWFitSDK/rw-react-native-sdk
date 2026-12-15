package com.rwfitble;

import com.alibaba.fastjson.JSONObject;
import com.example.blesdk.bean.sync.MuslimCountItemBean;
import com.example.blesdk.blering.DevicePushType;
import com.example.blesdk.blering.HealthDataType;
import com.example.blesdk.blering.PushData;
import com.example.blesdk.callback.data.HealthMeasurementCallback;
import com.example.blesdk.callback.data.HealthMeasurementResult;
import com.example.blesdk.callback.data.HealthRealtimeValue;

import org.junit.Test;
import java.util.ArrayList;
import java.util.List;

import static org.junit.Assert.*;

public class RealtimeMeasurementsTest {
    private static final String HR = "JL_HR_DATA_TRANSFER_KEY";
    private final List<Integer> states = new ArrayList<>();
    private final List<Integer> replies = new ArrayList<>();
    private final List<String> names = new ArrayList<>();
    private final List<JSONObject> events = new ArrayList<>();
    private HealthMeasurementCallback callback;
    private int code;
    private final RealtimeMeasurements measurements = new RealtimeMeasurements(
            (state, type, cb) -> {
                states.add(state);
                code = type;
                callback = cb;
            },
            (name, event) -> {
                names.add(name);
                events.add(event);
            });

    @Test public void countPushWorksWithoutMeasurementAndDuringOne() {
        MuslimCountItemBean item = new MuslimCountItemBean();
        item.setCount(27);
        item.setTimeMills(1780000000123L);
        PushData push = new PushData(DevicePushType.MUSLIM_COUNT, item, 0L);
        measurements.onDevicePush(push);
        assertTrue(states.isEmpty());
        assertEquals(List.of("rwfit:healthData"), names);
        assertEquals(10, events.get(0).getIntValue("dataType"));
        assertEquals(27, events.get(0).getIntValue("dataValue"));
        assertEquals(1780000000L, events.get(0).getLongValue("time"));

        measurements.control(HR, 1, replies::add);
        callback.onStarted();
        item.setCount(28);
        item.setTimeMills(1780000001L);
        measurements.onDevicePush(push);
        measurements.onDevicePush(new PushData(DevicePushType.POWER, item, 0L));
        assertEquals(2, events.size());
        assertEquals(28, events.get(1).getIntValue("dataValue"));
        assertEquals(1780000001L, events.get(1).getLongValue("time"));
        measurements.invalidate();
        measurements.onDevicePush(push);
        assertEquals(2, events.size());
    }

    @Test public void allSevenMetricsKeepRnTypesUnitsAndCompletion() {
        checkMetric("HR", HealthDataType.HEART_RATE, 1, 72);
        checkMetric("BO", HealthDataType.BLOOD_OXYGEN, 3, 97);
        checkMetric("BP", HealthDataType.BLOOD_PRESSURE, 4, 120);
        checkMetric("PRESSURE", HealthDataType.STRESS, 8, 42);
        checkMetric("BLOODSUGAR", HealthDataType.BLOOD_SUGAR, 9, 5.6);
        checkMetric("TEMP", HealthDataType.TEMPERATURE, 11, 36.7);
        checkMetric("HRV", HealthDataType.HRV, 13, 64);
    }

    private void checkMetric(String key, HealthDataType sdk, int rnType, double value) {
        int index = events.size();
        measurements.control("JL_" + key + "_DATA_TRANSFER_KEY", 1, replies::add);
        assertEquals(sdk.getCode(), code);
        assertTrue(replies.isEmpty());
        callback.onStarted();
        callback.onData(new HealthRealtimeValue(code, 1780000000L, value, 80));
        assertEquals(index + 1, events.size());
        JSONObject event = events.get(index);
        assertEquals("rwfit:healthData", names.get(index));
        assertEquals(rnType, event.getIntValue("dataType"));
        assertEquals(value, event.getDoubleValue("dataValue"), 0);
        assertEquals(1780000000L, event.getLongValue("time"));
        if (rnType == 4) assertEquals(80, event.getIntValue("diastolic"));
        else assertFalse(event.containsKey("diastolic"));
        callback.onFinished(new HealthMeasurementResult(code, true, 0));
        assertEquals("rwfit:realtimeMeasureComplete", names.get(index + 1));
        assertEquals(List.of(0), replies);
        replies.clear();
    }

    @Test public void stopsWaitForOriginalSessionAndIgnoreStaleCallbacks() {
        measurements.control(HR, 1, replies::add);
        HealthMeasurementCallback original = callback;
        original.onStarted();
        measurements.control(HR, 0, replies::add);
        measurements.control(HR, 0, replies::add);
        assertEquals(List.of(1, 0), states);
        assertEquals(List.of(0), replies);
        original.onFinished(new HealthMeasurementResult(code, true, 0));
        assertEquals(List.of(0, 0, 0), replies);
        measurements.control(HR, 1, replies::add);
        original.onData(new HealthRealtimeValue(code, 1, 70, 0));
        original.onFinished(new HealthMeasurementResult(code, true, 0));
        assertEquals(List.of("rwfit:realtimeMeasureComplete"), names);
        callback.onFinished(new HealthMeasurementResult(code, false, 9));
        assertEquals(List.of(0, 0, 0, 9), replies);
        assertEquals(1, names.size());
    }

    @Test public void competingStartCannotReplacePendingStopOrConsumeItsFailure() {
        measurements.control(HR, 1, replies::add);
        measurements.control(HR, 0, replies::add);
        measurements.control("JL_BO_DATA_TRANSFER_KEY", 1, replies::add);
        assertEquals(List.of(1, 0), states);
        assertEquals(List.of(-1), replies);
        callback.onStarted();
        callback.onFinished(new HealthMeasurementResult(code, false, 4));
        assertEquals(List.of(-1, 0, 4), replies);
        assertEquals(List.of("rwfit:realtimeMeasureComplete"), names);
    }
}
